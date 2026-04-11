package com.prelab.fhir.controller;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.prelab.fhir.config.ResourceRegistry;
import com.prelab.fhir.model.BaseResourceEntity;
import com.prelab.fhir.service.ResourceService;
import com.prelab.fhir.service.ResourceServiceRouter;
import com.prelab.fhir.service.SearchService;
import com.prelab.fhir.util.FhirIdGenerator;
import com.prelab.fhir.util.OperationOutcomeBuilder;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/fhir")
public class FhirResourceController {

    private static final MediaType FHIR_JSON = MediaType.parseMediaType("application/fhir+json; charset=utf-8");

    private final ResourceRegistry registry;
    private final ResourceServiceRouter router;
    private final SearchService searchService;
    private final ObjectMapper objectMapper;
    private final String baseUrl;

    public FhirResourceController(ResourceRegistry registry,
                                  ResourceServiceRouter router,
                                  SearchService searchService,
                                  ObjectMapper objectMapper,
                                  @Value("${prelab.fhir.base-url}") String baseUrl) {
        this.registry = registry;
        this.router = router;
        this.searchService = searchService;
        this.objectMapper = objectMapper;
        this.baseUrl = baseUrl;
    }

    @GetMapping(value = "/{type}", produces = "application/fhir+json")
    public ResponseEntity<Object> search(@PathVariable String type, HttpServletRequest request) {
        if (!registry.isSupported(type)) {
            return notFound("Resource type '" + type + "' is not supported");
        }

        Map<String, Object> bundle = searchService.search(type, request.getParameterMap());
        return ResponseEntity.ok().contentType(FHIR_JSON).body(bundle);
    }

    @GetMapping(value = "/{type}/{id}", produces = "application/fhir+json")
    public ResponseEntity<Object> read(@PathVariable String type, @PathVariable String id)
            throws JsonProcessingException {
        if (!registry.isSupported(type)) {
            return notFound("Resource type '" + type + "' is not supported");
        }
        if (!FhirIdGenerator.isValid(id)) {
            return badRequest("Invalid resource ID format: '" + id + "'");
        }

        ResourceService<?> service = router.getService(type);
        BaseResourceEntity entity = service.read(id);

        if (entity == null) {
            return notFound("Resource " + type + "/" + id + " not found");
        }
        if (entity.isDeleted()) {
            return ResponseEntity.status(HttpStatus.GONE)
                .contentType(FHIR_JSON)
                .body(OperationOutcomeBuilder.error("deleted",
                    "Resource " + type + "/" + id + " has been deleted"));
        }

        return ResponseEntity.ok()
            .contentType(FHIR_JSON)
            .eTag("W/\"" + entity.getVersionId() + "\"")
            .lastModified(entity.getLastUpdated())
            .body(objectMapper.readTree(entity.getResourceJson()));
    }

    @PostMapping(value = "/{type}", consumes = {"application/fhir+json", "application/json"},
                 produces = "application/fhir+json")
    public ResponseEntity<Object> create(@PathVariable String type, @RequestBody JsonNode body)
            throws JsonProcessingException {
        if (!registry.isSupported(type)) {
            return notFound("Resource type '" + type + "' is not supported");
        }

        String resourceType = body.path("resourceType").asText(null);
        if (!type.equals(resourceType)) {
            return badRequest("Resource type in body '" + resourceType +
                "' does not match URL type '" + type + "'");
        }

        ResourceService<?> service = router.getService(type);
        BaseResourceEntity entity = service.create(body);

        String location = baseUrl + "/" + type + "/" + entity.getFhirId() + "/_history/" + entity.getVersionId();
        return ResponseEntity.status(HttpStatus.CREATED)
            .contentType(FHIR_JSON)
            .header("Location", location)
            .eTag("W/\"" + entity.getVersionId() + "\"")
            .lastModified(entity.getLastUpdated())
            .body(objectMapper.readTree(entity.getResourceJson()));
    }

    @PutMapping(value = "/{type}/{id}", consumes = {"application/fhir+json", "application/json"},
                produces = "application/fhir+json")
    public ResponseEntity<Object> update(@PathVariable String type, @PathVariable String id,
                                         @RequestBody JsonNode body) throws JsonProcessingException {
        if (!registry.isSupported(type)) {
            return notFound("Resource type '" + type + "' is not supported");
        }
        if (!FhirIdGenerator.isValid(id)) {
            return badRequest("Invalid resource ID format: '" + id + "'");
        }

        String resourceType = body.path("resourceType").asText(null);
        if (!type.equals(resourceType)) {
            return badRequest("Resource type in body '" + resourceType +
                "' does not match URL type '" + type + "'");
        }

        String bodyId = body.path("id").asText(null);
        if (bodyId != null && !bodyId.equals(id)) {
            return badRequest("Resource ID in body '" + bodyId +
                "' does not match URL ID '" + id + "'");
        }

        ResourceService<?> service = router.getService(type);
        // Check if this is a create or update
        BaseResourceEntity existing = service.read(id);
        boolean isCreate = (existing == null || existing.isDeleted());

        BaseResourceEntity entity = service.upsert(id, body);

        String location = baseUrl + "/" + type + "/" + entity.getFhirId() + "/_history/" + entity.getVersionId();
        HttpStatus status = isCreate ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status)
            .contentType(FHIR_JSON)
            .header("Location", location)
            .eTag("W/\"" + entity.getVersionId() + "\"")
            .lastModified(entity.getLastUpdated())
            .body(objectMapper.readTree(entity.getResourceJson()));
    }

    @DeleteMapping(value = "/{type}/{id}", produces = "application/fhir+json")
    public ResponseEntity<Object> delete(@PathVariable String type, @PathVariable String id) {
        if (!registry.isSupported(type)) {
            return notFound("Resource type '" + type + "' is not supported");
        }
        if (!FhirIdGenerator.isValid(id)) {
            return badRequest("Invalid resource ID format: '" + id + "'");
        }

        ResourceService<?> service = router.getService(type);
        service.delete(id);

        return ResponseEntity.ok()
            .contentType(FHIR_JSON)
            .body(OperationOutcomeBuilder.info("Resource " + type + "/" + id + " has been deleted"));
    }

    private ResponseEntity<Object> notFound(String message) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
            .contentType(FHIR_JSON)
            .body(OperationOutcomeBuilder.error("not-found", message));
    }

    private ResponseEntity<Object> badRequest(String message) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
            .contentType(FHIR_JSON)
            .body(OperationOutcomeBuilder.error("invalid", message));
    }
}
