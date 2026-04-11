package com.prelab.fhir.repository;

import com.prelab.fhir.model.PatientEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface PatientRepository extends JpaRepository<PatientEntity, Long> {
    Optional<PatientEntity> findByFhirId(String fhirId);
    boolean existsByFhirId(String fhirId);
}
