package com.prelab.fhir.repository;

import com.prelab.fhir.model.ServiceRequestEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface ServiceRequestRepository extends JpaRepository<ServiceRequestEntity, Long> {
    Optional<ServiceRequestEntity> findByFhirId(String fhirId);
    boolean existsByFhirId(String fhirId);
}
