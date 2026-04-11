package com.prelab.fhir.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.prelab.fhir.model.PractitionerEntity;
import com.prelab.fhir.repository.PractitionerRepository;
import com.prelab.fhir.repository.ResourceCodeRepository;
import com.prelab.fhir.repository.ResourceIdentifierRepository;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
public class PractitionerService extends AbstractResourceService<PractitionerEntity> {

    private final PractitionerRepository repository;

    public PractitionerService(ObjectMapper objectMapper,
                               ResourceIdentifierRepository identifierRepo,
                               ResourceCodeRepository codeRepo,
                               PractitionerRepository repository) {
        super(objectMapper, identifierRepo, codeRepo);
        this.repository = repository;
    }

    @Override public String getResourceType() { return "Practitioner"; }
    @Override protected JpaRepository<PractitionerEntity, Long> getRepository() { return repository; }
    @Override protected Optional<PractitionerEntity> findByFhirId(String fhirId) { return repository.findByFhirId(fhirId); }
    @Override protected PractitionerEntity newEntity() { return new PractitionerEntity(); }

    @Override
    protected void applySearchFields(PractitionerEntity entity, JsonNode resource) {
        JsonNode name = resource.path("name");
        if (name.isArray() && !name.isEmpty()) {
            JsonNode first = name.get(0);
            entity.setFamilyName(first.path("family").asText(null));
            JsonNode given = first.path("given");
            if (given.isArray() && !given.isEmpty()) {
                entity.setGivenName(given.get(0).asText(null));
            }
        }
    }
}
