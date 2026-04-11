package com.prelab.fhir.repository;

import com.prelab.fhir.model.LocationEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface LocationRepository extends JpaRepository<LocationEntity, Long> {
    Optional<LocationEntity> findByFhirId(String fhirId);
    boolean existsByFhirId(String fhirId);
}
