package com.prelab.fhir.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.prelab.fhir.model.ResourceCode;
import com.prelab.fhir.model.ServiceRequestEntity;
import com.prelab.fhir.repository.ResourceCodeRepository;
import com.prelab.fhir.repository.ResourceIdentifierRepository;
import com.prelab.fhir.repository.ServiceRequestRepository;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
public class ServiceRequestService extends AbstractResourceService<ServiceRequestEntity> {

    private final ServiceRequestRepository repository;

    public ServiceRequestService(ObjectMapper objectMapper,
                                 ResourceIdentifierRepository identifierRepo,
                                 ResourceCodeRepository codeRepo,
                                 ServiceRequestRepository repository) {
        super(objectMapper, identifierRepo, codeRepo);
        this.repository = repository;
    }

    @Override public String getResourceType() { return "ServiceRequest"; }
    @Override protected JpaRepository<ServiceRequestEntity, Long> getRepository() { return repository; }
    @Override protected Optional<ServiceRequestEntity> findByFhirId(String fhirId) { return repository.findByFhirId(fhirId); }
    @Override protected ServiceRequestEntity newEntity() { return new ServiceRequestEntity(); }

    @Override
    protected void applySearchFields(ServiceRequestEntity entity, JsonNode resource) {
        entity.setStatus(resource.path("status").asText(null));
        entity.setIntent(resource.path("intent").asText(null));

        String patRef = resource.path("subject").path("reference").asText(null);
        if (patRef != null) {
            int slash = patRef.lastIndexOf('/');
            entity.setPatientReference(slash >= 0 ? patRef.substring(slash + 1) : patRef);
        }
        String reqRef = resource.path("requester").path("reference").asText(null);
        if (reqRef != null) {
            int slash = reqRef.lastIndexOf('/');
            entity.setRequesterReference(slash >= 0 ? reqRef.substring(slash + 1) : reqRef);
        }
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
