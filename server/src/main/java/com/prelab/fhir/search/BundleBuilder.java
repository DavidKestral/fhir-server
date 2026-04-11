package com.prelab.fhir.search;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.*;

public class BundleBuilder {

    private final String baseUrl;
    private final ObjectMapper objectMapper;

    public BundleBuilder(String baseUrl, ObjectMapper objectMapper) {
        this.baseUrl = baseUrl;
        this.objectMapper = objectMapper;
    }

    public Map<String, Object> buildSearchBundle(
            String resourceType,
            List<String> resourceJsons,
            int total,
            int count,
            int offset,
            String selfUrl,
            List<IncludedResource> includedResources
    ) {
        Map<String, Object> bundle = new LinkedHashMap<>();
        bundle.put("resourceType", "Bundle");
        bundle.put("type", "searchset");
        bundle.put("total", total);

        // Links
        List<Map<String, String>> links = new ArrayList<>();
        links.add(Map.of("relation", "self", "url", selfUrl));
        if (offset + count < total) {
            String nextUrl = replaceParam(selfUrl, "_offset", String.valueOf(offset + count));
            links.add(Map.of("relation", "next", "url", nextUrl));
        }
        if (offset > 0) {
            int prevOffset = Math.max(0, offset - count);
            String prevUrl = replaceParam(selfUrl, "_offset", String.valueOf(prevOffset));
            links.add(Map.of("relation", "previous", "url", prevUrl));
        }
        bundle.put("link", links);

        // Entries
        List<Map<String, Object>> entries = new ArrayList<>();
        for (String json : resourceJsons) {
            try {
                JsonNode resource = objectMapper.readTree(json);
                String id = resource.path("id").asText();
                Map<String, Object> entry = new LinkedHashMap<>();
                entry.put("fullUrl", baseUrl + "/" + resourceType + "/" + id);
                entry.put("resource", resource);
                entry.put("search", Map.of("mode", "match"));
                entries.add(entry);
            } catch (JsonProcessingException e) {
                // Skip malformed entries
            }
        }

        // Included resources
        if (includedResources != null) {
            for (IncludedResource inc : includedResources) {
                try {
                    JsonNode resource = objectMapper.readTree(inc.resourceJson());
                    String id = resource.path("id").asText();
                    Map<String, Object> entry = new LinkedHashMap<>();
                    entry.put("fullUrl", baseUrl + "/" + inc.resourceType() + "/" + id);
                    entry.put("resource", resource);
                    entry.put("search", Map.of("mode", "include"));
                    entries.add(entry);
                } catch (JsonProcessingException e) {
                    // Skip malformed entries
                }
            }
        }

        bundle.put("entry", entries);
        return bundle;
    }

    private String replaceParam(String url, String param, String value) {
        // Check if param already exists in URL
        if (url.contains(param + "=")) {
            return url.replaceAll(param + "=[^&]*", param + "=" + value);
        }
        // Add param
        String separator = url.contains("?") ? "&" : "?";
        return url + separator + param + "=" + value;
    }

    public record IncludedResource(String resourceType, String resourceJson) {}
}
