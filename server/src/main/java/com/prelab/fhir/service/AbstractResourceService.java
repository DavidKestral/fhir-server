package com.prelab.fhir.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.prelab.fhir.model.BaseResourceEntity;
import com.prelab.fhir.model.ResourceCode;
import com.prelab.fhir.model.ResourceIdentifier;
import com.prelab.fhir.repository.ResourceCodeRepository;
import com.prelab.fhir.repository.ResourceIdentifierRepository;
import com.prelab.fhir.util.FhirIdGenerator;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.*;

public abstract class AbstractResourceService<E extends BaseResourceEntity> implements ResourceService<E> {

    private static final DateTimeFormatter FHIR_INSTANT =
        DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'+00:00'").withZone(ZoneOffset.UTC);

    protected final ObjectMapper objectMapper;
    protected final ResourceIdentifierRepository identifierRepo;
    protected final ResourceCodeRepository codeRepo;

    protected AbstractResourceService(ObjectMapper objectMapper,
                                      ResourceIdentifierRepository identifierRepo,
                                      ResourceCodeRepository codeRepo) {
        this.objectMapper = objectMapper;
        this.identifierRepo = identifierRepo;
        this.codeRepo = codeRepo;
    }

    protected abstract JpaRepository<E, Long> getRepository();
    protected abstract Optional<E> findByFhirId(String fhirId);
    protected abstract E newEntity();
    protected abstract void applySearchFields(E entity, JsonNode resource);

    protected List<ResourceIdentifier> extractIdentifiers(String fhirId, JsonNode resource) {
        List<ResourceIdentifier> identifiers = new ArrayList<>();
        JsonNode identifierArray = resource.path("identifier");
        if (identifierArray.isArray()) {
            for (JsonNode id : identifierArray) {
                String system = id.path("type").path("coding").path(0).path("system").asText(null);
                String value = id.path("value").asText(null);
                String idSystem = id.path("system").asText(null);
                if (idSystem != null) system = idSystem;
                if (value != null) {
                    identifiers.add(new ResourceIdentifier(getResourceType(), fhirId, system, value));
                }
            }
        }
        return identifiers;
    }

    protected List<ResourceCode> extractCodes(String fhirId, JsonNode resource) {
        return Collections.emptyList();
    }

    private String buildResourceJson(JsonNode resource, String fhirId, int versionId, Instant lastUpdated) {
        ObjectNode root = resource.deepCopy();
        root.put("id", fhirId);

        ObjectNode meta;
        if (root.has("meta")) {
            meta = (ObjectNode) root.get("meta");
        } else {
            meta = objectMapper.createObjectNode();
            root.set("meta", meta);
        }
        meta.put("versionId", String.valueOf(versionId));
        meta.put("lastUpdated", FHIR_INSTANT.format(lastUpdated));

        return root.toString();
    }

    @Override
    @Transactional(readOnly = true)
    public E read(String fhirId) {
        return findByFhirId(fhirId).orElse(null);
    }

    @Override
    @Transactional
    public E create(JsonNode resource) {
        String fhirId = FhirIdGenerator.generate();
        Instant now = Instant.now();

        E entity = newEntity();
        entity.setFhirId(fhirId);
        entity.setVersionId(1);
        entity.setLastUpdated(now);
        entity.setResourceJson(buildResourceJson(resource, fhirId, 1, now));
        entity.setDeleted(false);
        applySearchFields(entity, resource);

        entity = getRepository().save(entity);

        List<ResourceIdentifier> identifiers = extractIdentifiers(fhirId, resource);
        if (!identifiers.isEmpty()) {
            identifierRepo.saveAll(identifiers);
        }
        List<ResourceCode> codes = extractCodes(fhirId, resource);
        if (!codes.isEmpty()) {
            codeRepo.saveAll(codes);
        }

        return entity;
    }

    @Override
    @Transactional
    public E upsert(String fhirId, JsonNode resource) {
        Optional<E> existing = findByFhirId(fhirId);
        Instant now = Instant.now();

        E entity;
        boolean isCreate;
        if (existing.isPresent()) {
            entity = existing.get();
            int newVersion = entity.getVersionId() + 1;
            entity.setVersionId(newVersion);
            entity.setLastUpdated(now);
            entity.setResourceJson(buildResourceJson(resource, fhirId, newVersion, now));
            entity.setDeleted(false);
            applySearchFields(entity, resource);
            isCreate = false;
        } else {
            entity = newEntity();
            entity.setFhirId(fhirId);
            entity.setVersionId(1);
            entity.setLastUpdated(now);
            entity.setResourceJson(buildResourceJson(resource, fhirId, 1, now));
            entity.setDeleted(false);
            applySearchFields(entity, resource);
            isCreate = true;
        }

        entity = getRepository().save(entity);

        // Re-extract identifiers and codes
        identifierRepo.deleteByResourceTypeAndResourceFhirId(getResourceType(), fhirId);
        List<ResourceIdentifier> identifiers = extractIdentifiers(fhirId, resource);
        if (!identifiers.isEmpty()) {
            identifierRepo.saveAll(identifiers);
        }

        codeRepo.deleteByResourceTypeAndResourceFhirId(getResourceType(), fhirId);
        List<ResourceCode> codes = extractCodes(fhirId, resource);
        if (!codes.isEmpty()) {
            codeRepo.saveAll(codes);
        }

        return entity;
    }

    @Override
    @Transactional
    public void delete(String fhirId) {
        findByFhirId(fhirId).ifPresent(entity -> {
            entity.setDeleted(true);
            getRepository().save(entity);
        });
    }
}
