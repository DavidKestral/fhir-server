package com.prelab.fhir.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.prelab.fhir.model.ActivityDefinitionEntity;
import com.prelab.fhir.model.ResourceCode;
import com.prelab.fhir.repository.ActivityDefinitionRepository;
import com.prelab.fhir.repository.ResourceCodeRepository;
import com.prelab.fhir.repository.ResourceIdentifierRepository;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
public class ActivityDefinitionService extends AbstractResourceService<ActivityDefinitionEntity> {

    private final ActivityDefinitionRepository repository;

    public ActivityDefinitionService(ObjectMapper objectMapper,
                                     ResourceIdentifierRepository identifierRepo,
                                     ResourceCodeRepository codeRepo,
                                     ActivityDefinitionRepository repository) {
        super(objectMapper, identifierRepo, codeRepo);
        this.repository = repository;
    }

    @Override public String getResourceType() { return "ActivityDefinition"; }
    @Override protected JpaRepository<ActivityDefinitionEntity, Long> getRepository() { return repository; }
    @Override protected Optional<ActivityDefinitionEntity> findByFhirId(String fhirId) { return repository.findByFhirId(fhirId); }
    @Override protected ActivityDefinitionEntity newEntity() { return new ActivityDefinitionEntity(); }

    @Override
    protected void applySearchFields(ActivityDefinitionEntity entity, JsonNode resource) {
        entity.setName(resource.path("name").asText(null));
        entity.setTitle(resource.path("title").asText(null));
        entity.setStatus(resource.path("status").asText(null));
    }

    @Override
    protected List<ResourceCode> extractCodes(String fhirId, JsonNode resource) {
        List<ResourceCode> codes = new ArrayList<>();
        JsonNode coding = resource.path("code").path("coding");
        if (coding.isArray()) {
            for (JsonNode c : coding) {
                String system = c.path("system").asText(null);
                String code = c.path("code").asText(null);
                if (code != null) {
                    codes.add(new ResourceCode(getResourceType(), fhirId, system, code));
                }
            }
        }
        return codes;
    }
}
