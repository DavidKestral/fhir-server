package com.prelab.fhir.model;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "audit_log", schema = "prelab", indexes = {
    @Index(name = "ix_audit_timestamp", columnList = "timestamp")
})
public class AuditLogEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "timestamp", nullable = false)
    private Instant timestamp;

    @Column(name = "action", nullable = false, length = 10)
    private String action;

    @Column(name = "resource_type", nullable = false, length = 40)
    private String resourceType;

    @Column(name = "resource_id", nullable = false, length = 64)
    private String resourceId;

    @Column(name = "source_ip", length = 45)
    private String sourceIp;

    @Column(name = "client_identity", length = 100)
    private String clientIdentity;

    @Column(name = "http_method", length = 10)
    private String httpMethod;

    @Column(name = "http_path", length = 255)
    private String httpPath;

    @Column(name = "http_status")
    private Integer httpStatus;

    @Column(name = "previous_version_id")
    private Integer previousVersionId;

    @Column(name = "new_version_id")
    private Integer newVersionId;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Instant getTimestamp() { return timestamp; }
    public void setTimestamp(Instant timestamp) { this.timestamp = timestamp; }

    public String getAction() { return action; }
    public void setAction(String action) { this.action = action; }

    public String getResourceType() { return resourceType; }
    public void setResourceType(String resourceType) { this.resourceType = resourceType; }

    public String getResourceId() { return resourceId; }
    public void setResourceId(String resourceId) { this.resourceId = resourceId; }

    public String getSourceIp() { return sourceIp; }
    public void setSourceIp(String sourceIp) { this.sourceIp = sourceIp; }

    public String getClientIdentity() { return clientIdentity; }
    public void setClientIdentity(String clientIdentity) { this.clientIdentity = clientIdentity; }

    public String getHttpMethod() { return httpMethod; }
    public void setHttpMethod(String httpMethod) { this.httpMethod = httpMethod; }

    public String getHttpPath() { return httpPath; }
    public void setHttpPath(String httpPath) { this.httpPath = httpPath; }

    public Integer getHttpStatus() { return httpStatus; }
    public void setHttpStatus(Integer httpStatus) { this.httpStatus = httpStatus; }

    public Integer getPreviousVersionId() { return previousVersionId; }
    public void setPreviousVersionId(Integer previousVersionId) { this.previousVersionId = previousVersionId; }

    public Integer getNewVersionId() { return newVersionId; }
    public void setNewVersionId(Integer newVersionId) { this.newVersionId = newVersionId; }
}
