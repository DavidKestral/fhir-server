package com.prelab.fhir.search;

import com.prelab.fhir.config.ResourceRegistry;
import com.prelab.fhir.config.ResourceRegistry.ResourceDef;
import com.prelab.fhir.config.ResourceRegistry.SearchParamDef;

import java.util.*;

public class SearchParameterParser {

    private static final Set<String> GLOBAL_PARAMS = Set.of(
        "_count", "_offset", "_sort", "_include", "_revinclude", "_format", "_pretty"
    );

    public static List<ParsedSearchParameter> parse(Map<String, String[]> queryParams, ResourceDef resourceDef) {
        List<ParsedSearchParameter> parsed = new ArrayList<>();
        List<String> unknownParams = new ArrayList<>();

        for (Map.Entry<String, String[]> entry : queryParams.entrySet()) {
            String rawName = entry.getKey();
            String[] values = entry.getValue();

            if (GLOBAL_PARAMS.contains(rawName) || rawName.startsWith("_")) {
                continue;
            }

            // Extract modifier (e.g., "family:contains" -> name="family", modifier="contains")
            String paramName = rawName;
            String modifier = null;
            int colonIdx = rawName.indexOf(':');
            if (colonIdx > 0) {
                paramName = rawName.substring(0, colonIdx);
                modifier = rawName.substring(colonIdx + 1);
            }

            SearchParamDef def = findParamDef(paramName, resourceDef);
            if (def == null) {
                unknownParams.add(paramName);
                continue;
            }

            for (String value : values) {
                if (value != null && !value.isEmpty()) {
                    parsed.add(new ParsedSearchParameter(paramName, modifier, value, def.type()));
                }
            }
        }

        if (!unknownParams.isEmpty()) {
            throw new UnknownSearchParameterException(unknownParams, resourceDef.type());
        }

        return parsed;
    }

    private static SearchParamDef findParamDef(String name, ResourceDef resourceDef) {
        for (SearchParamDef sp : resourceDef.searchParams()) {
            if (sp.name().equals(name)) return sp;
        }
        return null;
    }

    public static class UnknownSearchParameterException extends RuntimeException {
        private final List<String> unknownParams;
        private final String resourceType;

        public UnknownSearchParameterException(List<String> unknownParams, String resourceType) {
            super("Unknown search parameter(s) for " + resourceType + ": " + unknownParams);
            this.unknownParams = unknownParams;
            this.resourceType = resourceType;
        }

        public List<String> getUnknownParams() { return unknownParams; }
        public String getResourceType() { return resourceType; }
    }
}
