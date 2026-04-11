package com.prelab.fhir.repository;

import com.prelab.fhir.model.ActivityDefinitionEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface ActivityDefinitionRepository extends JpaRepository<ActivityDefinitionEntity, Long> {
    Optional<ActivityDefinitionEntity> findByFhirId(String fhirId);
    boolean existsByFhirId(String fhirId);
}
