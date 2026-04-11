package com.prelab.fhir.controller;

import com.prelab.fhir.config.ResourceRegistry;
import com.prelab.fhir.config.ResourceRegistry.ResourceDef;
import com.prelab.fhir.config.ResourceRegistry.SearchParamDef;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.*;

@RestController
@RequestMapping("/fhir")
public class MetadataController {

    private static final MediaType FHIR_JSON = MediaType.parseMediaType("application/fhir+json; charset=utf-8");

    private final ResourceRegistry registry;
    private final String baseUrl;
    private Map<String, Object> capabilityStatement;

    public MetadataController(ResourceRegistry registry,
                              @Value("${prelab.fhir.base-url}") String baseUrl) {
        this.registry = registry;
        this.baseUrl = baseUrl;
    }

    @PostConstruct
    void buildCapabilityStatement() {
        List<Map<String, Object>> resourceDefs = new ArrayList<>();
        for (ResourceDef def : registry.getAllDefinitions()) {
            Map<String, Object> resource = new LinkedHashMap<>();
            resource.put("type", def.type());
            resource.put("profile", def.profile());
            resource.put("interaction", List.of(
                Map.of("code", "read"),
                Map.of("code", "create"),
                Map.of("code", "update"),
                Map.of("code", "delete"),
                Map.of("code", "search-type")
            ));

            List<Map<String, Object>> searchParams = new ArrayList<>();
            for (SearchParamDef sp : def.searchParams()) {
                searchParams.add(Map.of("name", sp.name(), "type", sp.type()));
            }
            // Add global search params
            searchParams.add(Map.of("name", "_count", "type", "number"));
            searchParams.add(Map.of("name", "_offset", "type", "number"));
            searchParams.add(Map.of("name", "_sort", "type", "string"));
            resource.put("searchParam", searchParams);

            resourceDefs.add(resource);
        }

        Map<String, Object> rest = new LinkedHashMap<>();
        rest.put("mode", "server");
        rest.put("resource", resourceDefs);

        capabilityStatement = new LinkedHashMap<>();
        capabilityStatement.put("resourceType", "CapabilityStatement");
        capabilityStatement.put("status", "active");
        capabilityStatement.put("date", LocalDate.now().toString());
        capabilityStatement.put("kind", "instance");
        capabilityStatement.put("fhirVersion", "4.0.1");
        capabilityStatement.put("format", List.of("json"));
        capabilityStatement.put("implementation", Map.of(
            "description", "PreLab FHIR Server",
            "url", baseUrl
        ));
        capabilityStatement.put("software", Map.of(
            "name", "PreLab FHIR Server",
            "version", "2.0.0"
        ));
        capabilityStatement.put("rest", List.of(rest));
    }

    @GetMapping(value = "/metadata", produces = "application/fhir+json")
    public ResponseEntity<Map<String, Object>> metadata() {
        return ResponseEntity.ok()
            .contentType(FHIR_JSON)
            .body(capabilityStatement);
    }
}
