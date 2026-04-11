package com.prelab.fhir.repository;

import com.prelab.fhir.model.ResourceIdentifier;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ResourceIdentifierRepository extends JpaRepository<ResourceIdentifier, Long> {
    void deleteByResourceTypeAndResourceFhirId(String resourceType, String resourceFhirId);
}
