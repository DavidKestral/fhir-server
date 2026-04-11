package com.prelab.fhir.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.prelab.fhir.model.BaseResourceEntity;

public interface ResourceService<E extends BaseResourceEntity> {

    String getResourceType();

    E read(String fhirId);

    E create(JsonNode resource);

    E upsert(String fhirId, JsonNode resource);

    void delete(String fhirId);
}
