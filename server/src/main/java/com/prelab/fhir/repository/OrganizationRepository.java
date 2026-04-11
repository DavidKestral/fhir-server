package com.prelab.fhir.repository;

import com.prelab.fhir.model.OrganizationEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface OrganizationRepository extends JpaRepository<OrganizationEntity, Long> {
    Optional<OrganizationEntity> findByFhirId(String fhirId);
    boolean existsByFhirId(String fhirId);
}
