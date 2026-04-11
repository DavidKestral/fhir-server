package com.prelab.fhir.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.prelab.fhir.model.OrganizationEntity;
import com.prelab.fhir.repository.OrganizationRepository;
import com.prelab.fhir.repository.ResourceCodeRepository;
import com.prelab.fhir.repository.ResourceIdentifierRepository;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
public class OrganizationService extends AbstractResourceService<OrganizationEntity> {

    private final OrganizationRepository repository;

    public OrganizationService(ObjectMapper objectMapper,
                               ResourceIdentifierRepository identifierRepo,
                               ResourceCodeRepository codeRepo,
                               OrganizationRepository repository) {
        super(objectMapper, identifierRepo, codeRepo);
        this.repository = repository;
    }

    @Override public String getResourceType() { return "Organization"; }
    @Override protected JpaRepository<OrganizationEntity, Long> getRepository() { return repository; }
    @Override protected Optional<OrganizationEntity> findByFhirId(String fhirId) { return repository.findByFhirId(fhirId); }
    @Override protected OrganizationEntity newEntity() { return new OrganizationEntity(); }

    @Override
    protected void applySearchFields(OrganizationEntity entity, JsonNode resource) {
        entity.setName(resource.path("name").asText(null));
        JsonNode active = resource.path("active");
        if (!active.isMissingNode() && !active.isNull()) {
            entity.setActive(active.asBoolean());
        }
    }
}
