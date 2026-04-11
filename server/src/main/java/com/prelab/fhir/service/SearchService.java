package com.prelab.fhir.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.prelab.fhir.config.ResourceRegistry;
import com.prelab.fhir.config.ResourceRegistry.ResourceDef;
import com.prelab.fhir.search.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
public class SearchService {

    private final ResourceRegistry registry;
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;
    private final IncludeResolver includeResolver;
    private final String baseUrl;
    private final int defaultPageSize;
    private final int maxPageSize;

    public SearchService(ResourceRegistry registry,
                         JdbcTemplate jdbcTemplate,
                         ObjectMapper objectMapper,
                         IncludeResolver includeResolver,
                         @Value("${prelab.fhir.base-url}") String baseUrl,
                         @Value("${prelab.fhir.default-page-size}") int defaultPageSize,
                         @Value("${prelab.fhir.max-page-size}") int maxPageSize) {
        this.registry = registry;
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
        this.includeResolver = includeResolver;
        this.baseUrl = baseUrl;
        this.defaultPageSize = defaultPageSize;
        this.maxPageSize = maxPageSize;
    }

    public Map<String, Object> search(String resourceType, Map<String, String[]> queryParams) {
        ResourceDef resourceDef = registry.getDefinition(resourceType);

        // Parse _count and _offset
        int count = getIntParam(queryParams, "_count", defaultPageSize);
        if (count < 1) count = 1;
        if (count > maxPageSize) count = maxPageSize;
        int offset = getIntParam(queryParams, "_offset", 0);
        if (offset < 0) offset = 0;
        String sort = getStringParam(queryParams, "_sort");
        String[] includes = queryParams.getOrDefault("_include", new String[0]);
        String[] revIncludes = queryParams.getOrDefault("_revinclude", new String[0]);

        // Parse search parameters (validates against registry)
        List<ParsedSearchParameter> params = SearchParameterParser.parse(queryParams, resourceDef);

        // Build queries
        SearchQueryBuilder qb = new SearchQueryBuilder(resourceDef, params, count, offset, sort);
        String countSql = qb.buildCountSql();
        String searchSql = qb.buildSearchSql();
        Object[] countParams = qb.getCountParams();
        Object[] searchParams = qb.getSearchParams();

        // Execute
        Integer total = jdbcTemplate.queryForObject(countSql, Integer.class, countParams);
        if (total == null) total = 0;

        List<Map<String, Object>> rows = jdbcTemplate.queryForList(searchSql, searchParams);
        List<String> resourceJsons = new ArrayList<>();
        List<String> matchedFhirIds = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            resourceJsons.add((String) row.get("resource_json"));
            matchedFhirIds.add((String) row.get("fhir_id"));
        }

        // Resolve includes
        List<BundleBuilder.IncludedResource> includedResources = new ArrayList<>();
        if (includes.length > 0) {
            includedResources.addAll(includeResolver.resolveIncludes(resourceType, resourceJsons, includes));
        }
        if (revIncludes.length > 0) {
            includedResources.addAll(includeResolver.resolveRevIncludes(resourceType, matchedFhirIds, revIncludes));
        }

        // Build self URL
        String selfUrl = buildSelfUrl(resourceType, queryParams, count, offset);

        // Build bundle
        BundleBuilder builder = new BundleBuilder(baseUrl, objectMapper);
        return builder.buildSearchBundle(resourceType, resourceJsons, total, count, offset,
            selfUrl, includedResources);
    }

    private String buildSelfUrl(String resourceType, Map<String, String[]> queryParams, int count, int offset) {
        StringBuilder url = new StringBuilder(baseUrl).append("/").append(resourceType).append("?");
        boolean first = true;
        for (Map.Entry<String, String[]> entry : queryParams.entrySet()) {
            String key = entry.getKey();
            if ("_count".equals(key) || "_offset".equals(key)) continue;
            for (String val : entry.getValue()) {
                if (!first) url.append("&");
                url.append(key).append("=").append(val);
                first = false;
            }
        }
        if (!first) url.append("&");
        url.append("_count=").append(count).append("&_offset=").append(offset);
        return url.toString();
    }

    private int getIntParam(Map<String, String[]> params, String name, int defaultValue) {
        String[] values = params.get(name);
        if (values != null && values.length > 0) {
            try {
                return Integer.parseInt(values[0]);
            } catch (NumberFormatException e) {
                return defaultValue;
            }
        }
        return defaultValue;
    }

    private String getStringParam(Map<String, String[]> params, String name) {
        String[] values = params.get(name);
        if (values != null && values.length > 0) {
            return values[0];
        }
        return null;
    }
}
