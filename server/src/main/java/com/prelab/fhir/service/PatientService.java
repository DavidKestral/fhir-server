package com.prelab.fhir.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.prelab.fhir.model.PatientEntity;
import com.prelab.fhir.repository.PatientRepository;
import com.prelab.fhir.repository.ResourceCodeRepository;
import com.prelab.fhir.repository.ResourceIdentifierRepository;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.Optional;

@Service
public class PatientService extends AbstractResourceService<PatientEntity> {

    private final PatientRepository repository;

    public PatientService(ObjectMapper objectMapper,
                          ResourceIdentifierRepository identifierRepo,
                          ResourceCodeRepository codeRepo,
                          PatientRepository repository) {
        super(objectMapper, identifierRepo, codeRepo);
        this.repository = repository;
    }

    @Override public String getResourceType() { return "Patient"; }
    @Override protected JpaRepository<PatientEntity, Long> getRepository() { return repository; }
    @Override protected Optional<PatientEntity> findByFhirId(String fhirId) { return repository.findByFhirId(fhirId); }
    @Override protected PatientEntity newEntity() { return new PatientEntity(); }

    @Override
    protected void applySearchFields(PatientEntity entity, JsonNode resource) {
        JsonNode name = resource.path("name");
        if (name.isArray() && !name.isEmpty()) {
            JsonNode first = name.get(0);
            entity.setFamilyName(textOrNull(first, "family"));
            JsonNode given = first.path("given");
            if (given.isArray() && !given.isEmpty()) {
                entity.setGivenName(given.get(0).asText(null));
            }
        }
        String birthDate = resource.path("birthDate").asText(null);
        if (birthDate != null) {
            entity.setBirthDate(LocalDate.parse(birthDate));
        }
        entity.setGender(resource.path("gender").asText(null));
    }

    private String textOrNull(JsonNode node, String field) {
        JsonNode val = node.path(field);
        return val.isMissingNode() || val.isNull() ? null : val.asText();
    }
}
