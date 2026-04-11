package com.prelab.fhir.search;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.*;

@Component
public class IncludeResolver {

    private record IncludeDef(String jsonPath, String targetType, String targetTable) {}

    // _include: from the matched resource's JSON, extract the referenced ID
    private static final Map<String, IncludeDef> INCLUDE_DEFS = Map.of(
        "Location:organization", new IncludeDef("managingOrganization.reference", "Organization", "organizations"),
        "ServiceRequest:patient", new IncludeDef("subject.reference", "Patient", "patients"),
        "ServiceRequest:requester", new IncludeDef("requester.reference", "Practitioner", "practitioners")
    );

    // _revinclude: from reverse table, find resources that reference the matched IDs
    private record RevIncludeDef(String reverseTable, String reverseColumn, String reverseType) {}

    private static final Map<String, RevIncludeDef> REVINCLUDE_DEFS = Map.of(
        "ServiceRequest:patient", new RevIncludeDef("service_requests", "patient_reference", "ServiceRequest"),
        "ServiceRequest:requester", new RevIncludeDef("service_requests", "requester_reference", "ServiceRequest"),
        "Location:organization", new RevIncludeDef("locations", "managing_organization_id", "Location")
    );

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public IncludeResolver(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    public List<BundleBuilder.IncludedResource> resolveIncludes(
            String sourceType, List<String> resourceJsons, String[] includeParams) {

        if (includeParams == null || includeParams.length == 0) return Collections.emptyList();

        List<BundleBuilder.IncludedResource> results = new ArrayList<>();
        Set<String> seen = new HashSet<>();

        for (String include : includeParams) {
            IncludeDef def = INCLUDE_DEFS.get(include);
            if (def == null) continue;

            // Extract referenced IDs from matched resource JSONs
            Set<String> refIds = new HashSet<>();
            for (String json : resourceJsons) {
                String refId = extractReferenceId(json, def.jsonPath);
                if (refId != null) refIds.add(refId);
            }

            if (refIds.isEmpty()) continue;

            // Batch-fetch referenced resources
            String placeholders = String.join(",", Collections.nCopies(refIds.size(), "?"));
            String sql = "SELECT resource_json FROM prelab." + def.targetTable +
                " WHERE fhir_id IN (" + placeholders + ") AND deleted = 0";

            List<String> jsons = jdbcTemplate.queryForList(sql, refIds.toArray(), String.class);
            for (String json : jsons) {
                String key = def.targetType + ":" + json.hashCode();
                if (seen.add(key)) {
                    results.add(new BundleBuilder.IncludedResource(def.targetType, json));
                }
            }
        }

        return results;
    }

    public List<BundleBuilder.IncludedResource> resolveRevIncludes(
            String sourceType, List<String> matchedFhirIds, String[] revincludeParams) {

        if (revincludeParams == null || revincludeParams.length == 0) return Collections.emptyList();

        List<BundleBuilder.IncludedResource> results = new ArrayList<>();
        Set<String> seen = new HashSet<>();

        for (String revinclude : revincludeParams) {
            RevIncludeDef def = REVINCLUDE_DEFS.get(revinclude);
            if (def == null) continue;

            if (matchedFhirIds.isEmpty()) continue;

            String placeholders = String.join(",", Collections.nCopies(matchedFhirIds.size(), "?"));
            String sql = "SELECT resource_json FROM prelab." + def.reverseTable +
                " WHERE " + def.reverseColumn + " IN (" + placeholders + ") AND deleted = 0";

            List<String> jsons = jdbcTemplate.queryForList(sql, matchedFhirIds.toArray(), String.class);
            for (String json : jsons) {
                String key = def.reverseType + ":" + json.hashCode();
                if (seen.add(key)) {
                    results.add(new BundleBuilder.IncludedResource(def.reverseType, json));
                }
            }
        }

        return results;
    }

    private String extractReferenceId(String resourceJson, String jsonPath) {
        try {
            JsonNode root = objectMapper.readTree(resourceJson);
            String[] parts = jsonPath.split("\\.");
            JsonNode node = root;
            for (String part : parts) {
                node = node.path(part);
            }
            String ref = node.asText(null);
            if (ref == null) return null;
            // Extract ID from "Organization/prelab-org" -> "prelab-org"
            int slash = ref.lastIndexOf('/');
            return slash >= 0 ? ref.substring(slash + 1) : ref;
        } catch (Exception e) {
            return null;
        }
    }
}
