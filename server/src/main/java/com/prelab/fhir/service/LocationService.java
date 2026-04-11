package com.prelab.fhir.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.prelab.fhir.model.LocationEntity;
import com.prelab.fhir.repository.LocationRepository;
import com.prelab.fhir.repository.ResourceCodeRepository;
import com.prelab.fhir.repository.ResourceIdentifierRepository;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
public class LocationService extends AbstractResourceService<LocationEntity> {

    private final LocationRepository repository;

    public LocationService(ObjectMapper objectMapper,
                           ResourceIdentifierRepository identifierRepo,
                           ResourceCodeRepository codeRepo,
                           LocationRepository repository) {
        super(objectMapper, identifierRepo, codeRepo);
        this.repository = repository;
    }

    @Override public String getResourceType() { return "Location"; }
    @Override protected JpaRepository<LocationEntity, Long> getRepository() { return repository; }
    @Override protected Optional<LocationEntity> findByFhirId(String fhirId) { return repository.findByFhirId(fhirId); }
    @Override protected LocationEntity newEntity() { return new LocationEntity(); }

    @Override
    protected void applySearchFields(LocationEntity entity, JsonNode resource) {
        entity.setName(resource.path("name").asText(null));
        entity.setStatus(resource.path("status").asText(null));
        String orgRef = resource.path("managingOrganization").path("reference").asText(null);
        if (orgRef != null) {
            // Extract ID from "Organization/prelab-org"
            int slash = orgRef.lastIndexOf('/');
            entity.setManagingOrganizationId(slash >= 0 ? orgRef.substring(slash + 1) : orgRef);
        }
    }
}
