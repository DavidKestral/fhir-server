package com.prelab.fhir.search;

import com.prelab.fhir.config.ResourceRegistry.ResourceDef;
import com.prelab.fhir.config.ResourceRegistry.SearchParamDef;

import java.util.*;

public class SearchQueryBuilder {

    private final ResourceDef resourceDef;
    private final List<ParsedSearchParameter> params;
    private final int count;
    private final int offset;
    private final String sort;

    private final StringBuilder where = new StringBuilder();
    private final List<Object> queryParams = new ArrayList<>();

    public SearchQueryBuilder(ResourceDef resourceDef, List<ParsedSearchParameter> params,
                              int count, int offset, String sort) {
        this.resourceDef = resourceDef;
        this.params = params;
        this.count = count;
        this.offset = offset;
        this.sort = sort;
    }

    public String buildCountSql() {
        buildWhereClauses();
        return "SELECT COUNT(*) FROM prelab." + resourceDef.tableName() +
            " WHERE deleted = 0" + where;
    }

    public String buildSearchSql() {
        buildWhereClauses();
        String orderBy = buildOrderBy();
        return "SELECT resource_json, fhir_id, version_id, last_updated FROM prelab." + resourceDef.tableName() +
            " WHERE deleted = 0" + where +
            " ORDER BY " + orderBy +
            " OFFSET ? ROWS FETCH NEXT ? ROWS ONLY";
    }

    public Object[] getCountParams() {
        buildWhereClauses();
        return queryParams.toArray();
    }

    public Object[] getSearchParams() {
        buildWhereClauses();
        List<Object> all = new ArrayList<>(queryParams);
        all.add(offset);
        all.add(count);
        return all.toArray();
    }

    private boolean built = false;

    private void buildWhereClauses() {
        if (built) return;
        built = true;

        for (ParsedSearchParameter param : params) {
            SearchParamDef def = findDef(param.name());
            if (def == null) continue;

            switch (def.type()) {
                case "string" -> buildStringClause(param, def);
                case "token" -> buildTokenClause(param, def);
                case "date" -> buildDateClause(param, def);
                case "reference" -> buildReferenceClause(param, def);
            }
        }
    }

    private void buildStringClause(ParsedSearchParameter param, SearchParamDef def) {
        String column = def.column();
        if (column == null) return;

        if ("contains".equals(param.modifier())) {
            where.append(" AND LOWER(").append(column).append(") LIKE '%' + LOWER(?) + '%'");
            queryParams.add(param.value());
        } else if ("exact".equals(param.modifier())) {
            where.append(" AND ").append(column).append(" COLLATE Latin1_General_CS_AS = ?");
            queryParams.add(param.value());
        } else {
            // Default: case-insensitive prefix match
            where.append(" AND LOWER(").append(column).append(") LIKE LOWER(?) + '%'");
            queryParams.add(param.value());
        }
    }

    private void buildTokenClause(ParsedSearchParameter param, SearchParamDef def) {
        // _id is a special case
        if ("_id".equals(param.name())) {
            where.append(" AND fhir_id = ?");
            queryParams.add(param.value());
            return;
        }

        // identifier search uses the resource_identifiers table
        if (param.isIdentifierSearch()) {
            buildIdentifierSubquery(param);
            return;
        }

        // code search uses the resource_codes table
        if (param.isCodeSearch()) {
            buildCodeSubquery(param);
            return;
        }

        // Simple token (gender, status, intent, active)
        String column = def.column();
        if (column == null) return;
        where.append(" AND ").append(column).append(" = ?");
        queryParams.add(param.value());
    }

    private void buildIdentifierSubquery(ParsedSearchParameter param) {
        String value = param.value();
        int pipeIdx = value.indexOf('|');

        if (pipeIdx >= 0) {
            String system = value.substring(0, pipeIdx);
            String idValue = value.substring(pipeIdx + 1);
            if (system.isEmpty()) {
                // |value -> system IS NULL AND value = ?
                where.append(" AND fhir_id IN (SELECT resource_fhir_id FROM prelab.resource_identifiers")
                    .append(" WHERE resource_type = ? AND system IS NULL AND value = ?)");
                queryParams.add(resourceDef.type());
                queryParams.add(idValue);
            } else {
                // system|value
                where.append(" AND fhir_id IN (SELECT resource_fhir_id FROM prelab.resource_identifiers")
                    .append(" WHERE resource_type = ? AND system = ? AND value = ?)");
                queryParams.add(resourceDef.type());
                queryParams.add(system);
                queryParams.add(idValue);
            }
        } else {
            // value only (any system)
            where.append(" AND fhir_id IN (SELECT resource_fhir_id FROM prelab.resource_identifiers")
                .append(" WHERE resource_type = ? AND value = ?)");
            queryParams.add(resourceDef.type());
            queryParams.add(value);
        }
    }

    private void buildCodeSubquery(ParsedSearchParameter param) {
        String value = param.value();
        int pipeIdx = value.indexOf('|');

        if (pipeIdx >= 0) {
            String system = value.substring(0, pipeIdx);
            String code = value.substring(pipeIdx + 1);
            if (system.isEmpty()) {
                where.append(" AND fhir_id IN (SELECT resource_fhir_id FROM prelab.resource_codes")
                    .append(" WHERE resource_type = ? AND system IS NULL AND code = ?)");
                queryParams.add(resourceDef.type());
                queryParams.add(code);
            } else {
                where.append(" AND fhir_id IN (SELECT resource_fhir_id FROM prelab.resource_codes")
                    .append(" WHERE resource_type = ? AND system = ? AND code = ?)");
                queryParams.add(resourceDef.type());
                queryParams.add(system);
                queryParams.add(code);
            }
        } else {
            where.append(" AND fhir_id IN (SELECT resource_fhir_id FROM prelab.resource_codes")
                .append(" WHERE resource_type = ? AND code = ?)");
            queryParams.add(resourceDef.type());
            queryParams.add(value);
        }
    }

    private void buildDateClause(ParsedSearchParameter param, SearchParamDef def) {
        String column = def.column();
        if (column == null) return;

        String value = param.value();
        String prefix = "eq";

        // Extract prefix (eq, ne, gt, lt, ge, le)
        if (value.length() > 2 && Character.isLetter(value.charAt(0)) && Character.isLetter(value.charAt(1))) {
            prefix = value.substring(0, 2);
            value = value.substring(2);
        }

        String op = switch (prefix) {
            case "eq" -> "=";
            case "ne" -> "!=";
            case "gt" -> ">";
            case "lt" -> "<";
            case "ge" -> ">=";
            case "le" -> "<=";
            default -> "=";
        };

        // Handle date precision (year, month, day)
        if (value.length() == 4) {
            // Year precision: match any date in that year
            if ("=".equals(op)) {
                where.append(" AND YEAR(").append(column).append(") = ?");
                queryParams.add(Integer.parseInt(value));
            } else {
                where.append(" AND ").append(column).append(" ").append(op).append(" ?");
                queryParams.add(value + "-01-01");
            }
        } else if (value.length() == 7) {
            // Month precision
            if ("=".equals(op)) {
                where.append(" AND YEAR(").append(column).append(") = ? AND MONTH(").append(column).append(") = ?");
                queryParams.add(Integer.parseInt(value.substring(0, 4)));
                queryParams.add(Integer.parseInt(value.substring(5, 7)));
            } else {
                where.append(" AND ").append(column).append(" ").append(op).append(" ?");
                queryParams.add(value + "-01");
            }
        } else {
            // Day precision
            where.append(" AND ").append(column).append(" ").append(op).append(" ?");
            queryParams.add(value);
        }
    }

    private void buildReferenceClause(ParsedSearchParameter param, SearchParamDef def) {
        String column = def.column();
        if (column == null) return;

        String value = param.value();
        // Extract ID from reference: "Organization/prelab-org" -> "prelab-org"
        // Also handle absolute URLs
        int slash = value.lastIndexOf('/');
        if (slash >= 0) {
            value = value.substring(slash + 1);
        }

        where.append(" AND ").append(column).append(" = ?");
        queryParams.add(value);
    }

    private String buildOrderBy() {
        if (sort != null && !sort.isEmpty()) {
            StringBuilder orderBy = new StringBuilder();
            String[] parts = sort.split(",");
            for (int i = 0; i < parts.length; i++) {
                String s = parts[i].trim();
                boolean desc = s.startsWith("-");
                if (desc) s = s.substring(1);

                String column = resourceDef.sortColumns().get(s);
                if (column == null) column = "last_updated";

                if (i > 0) orderBy.append(", ");
                orderBy.append(column);
                if (desc) orderBy.append(" DESC");
            }
            return orderBy.toString();
        }
        return "last_updated DESC";
    }

    private SearchParamDef findDef(String name) {
        for (SearchParamDef sp : resourceDef.searchParams()) {
            if (sp.name().equals(name)) return sp;
        }
        return null;
    }
}
