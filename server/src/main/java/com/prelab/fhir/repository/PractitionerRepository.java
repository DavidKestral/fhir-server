package com.prelab.fhir.repository;

import com.prelab.fhir.model.PractitionerEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface PractitionerRepository extends JpaRepository<PractitionerEntity, Long> {
    Optional<PractitionerEntity> findByFhirId(String fhirId);
    boolean existsByFhirId(String fhirId);
}
