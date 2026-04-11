package com.prelab.fhir.repository;

import com.prelab.fhir.model.ResourceCode;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ResourceCodeRepository extends JpaRepository<ResourceCode, Long> {
    void deleteByResourceTypeAndResourceFhirId(String resourceType, String resourceFhirId);
}
