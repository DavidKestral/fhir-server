package com.prelab.fhir.config;

import org.springframework.stereotype.Component;

import java.util.*;

@Component
public class ResourceRegistry {

    public record SearchParamDef(String name, String type, String column, boolean supportsModifiers) {}

    public record ResourceDef(
        String type,
        String tableName,
        String profile,
        List<SearchParamDef> searchParams,
        Map<String, String> sortColumns
    ) {}

    private final Map<String, ResourceDef> resources = new LinkedHashMap<>();

    public ResourceRegistry() {
        register("Patient", "patients",
            "http://hl7.org.au/fhir/core/StructureDefinition/au-core-patient",
            List.of(
                new SearchParamDef("family", "string", "family_name", true),
                new SearchParamDef("given", "string", "given_name", true),
                new SearchParamDef("birthdate", "date", "birth_date", false),
                new SearchParamDef("identifier", "token", null, false),
                new SearchParamDef("gender", "token", "gender", false),
                new SearchParamDef("_id", "token", "fhir_id", false)
            ),
            Map.of("family", "family_name", "given", "given_name", "birthdate", "birth_date",
                    "_id", "fhir_id", "_lastUpdated", "last_updated")
        );

        register("Practitioner", "practitioners",
            "http://hl7.org.au/fhir/core/StructureDefinition/au-core-practitioner",
            List.of(
                new SearchParamDef("family", "string", "family_name", true),
                new SearchParamDef("given", "string", "given_name", true),
                new SearchParamDef("identifier", "token", null, false),
                new SearchParamDef("_id", "token", "fhir_id", false)
            ),
            Map.of("family", "family_name", "given", "given_name",
                    "_id", "fhir_id", "_lastUpdated", "last_updated")
        );

        register("Organization", "organizations",
            "http://hl7.org.au/fhir/core/StructureDefinition/au-core-organization",
            List.of(
                new SearchParamDef("name", "string", "name", true),
                new SearchParamDef("identifier", "token", null, false),
                new SearchParamDef("active", "token", "active", false),
                new SearchParamDef("_id", "token", "fhir_id", false)
            ),
            Map.of("name", "name", "_id", "fhir_id", "_lastUpdated", "last_updated")
        );

        register("Location", "locations",
            "http://hl7.org.au/fhir/core/StructureDefinition/au-core-location",
            List.of(
                new SearchParamDef("name", "string", "name", true),
                new SearchParamDef("status", "token", "status", false),
                new SearchParamDef("organization", "reference", "managing_organization_id", false),
                new SearchParamDef("identifier", "token", null, false),
                new SearchParamDef("_id", "token", "fhir_id", false)
            ),
            Map.of("name", "name", "status", "status",
                    "_id", "fhir_id", "_lastUpdated", "last_updated")
        );

        register("ActivityDefinition", "activity_definitions",
            "http://hl7.org.au/fhir/ereq/StructureDefinition/au-erequesting-patholabtest",
            List.of(
                new SearchParamDef("name", "string", "name", true),
                new SearchParamDef("title", "string", "title", true),
                new SearchParamDef("status", "token", "status", false),
                new SearchParamDef("code", "token", null, false),
                new SearchParamDef("identifier", "token", null, false),
                new SearchParamDef("_id", "token", "fhir_id", false)
            ),
            Map.of("name", "name", "title", "title", "status", "status",
                    "_id", "fhir_id", "_lastUpdated", "last_updated")
        );

        register("ServiceRequest", "service_requests",
            "http://hl7.org.au/fhir/ereq/StructureDefinition/au-erequesting-servicerequest-path",
            List.of(
                new SearchParamDef("patient", "reference", "patient_reference", false),
                new SearchParamDef("requester", "reference", "requester_reference", false),
                new SearchParamDef("status", "token", "status", false),
                new SearchParamDef("intent", "token", "intent", false),
                new SearchParamDef("code", "token", null, false),
                new SearchParamDef("identifier", "token", null, false),
                new SearchParamDef("_id", "token", "fhir_id", false)
            ),
            Map.of("status", "status", "intent", "intent",
                    "_id", "fhir_id", "_lastUpdated", "last_updated")
        );
    }

    private void register(String type, String tableName, String profile,
                          List<SearchParamDef> searchParams, Map<String, String> sortColumns) {
        resources.put(type, new ResourceDef(type, tableName, profile, searchParams, sortColumns));
    }

    public boolean isSupported(String resourceType) {
        return resources.containsKey(resourceType);
    }

    public ResourceDef getDefinition(String resourceType) {
        return resources.get(resourceType);
    }

    public Collection<ResourceDef> getAllDefinitions() {
        return resources.values();
    }

    public Set<String> getSupportedTypes() {
        return resources.keySet();
    }
}
