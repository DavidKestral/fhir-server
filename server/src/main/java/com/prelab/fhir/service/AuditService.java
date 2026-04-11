package com.prelab.fhir.service;

import com.prelab.fhir.model.AuditLogEntity;
import com.prelab.fhir.repository.AuditLogRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
public class AuditService {

    private final AuditLogRepository auditLogRepository;

    public AuditService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    public void logAction(String action, String resourceType, String resourceId,
                          String sourceIp, String httpMethod, String httpPath,
                          int httpStatus, Integer previousVersionId, Integer newVersionId) {
        AuditLogEntity entry = new AuditLogEntity();
        entry.setTimestamp(Instant.now());
        entry.setAction(action);
        entry.setResourceType(resourceType);
        entry.setResourceId(resourceId);
        entry.setSourceIp(sourceIp);
        entry.setClientIdentity("anonymous");
        entry.setHttpMethod(httpMethod);
        entry.setHttpPath(httpPath);
        entry.setHttpStatus(httpStatus);
        entry.setPreviousVersionId(previousVersionId);
        entry.setNewVersionId(newVersionId);
        auditLogRepository.save(entry);
    }
}
