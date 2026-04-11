package com.prelab.fhir.model;

import jakarta.persistence.*;

@Entity
@Table(name = "resource_identifiers", schema = "prelab", indexes = {
    @Index(name = "ix_resid_system_value", columnList = "system, value"),
    @Index(name = "ix_resid_type_fhirid", columnList = "resource_type, resource_fhir_id")
})
public class ResourceIdentifier {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "resource_type", nullable = false, length = 40)
    private String resourceType;

    @Column(name = "resource_fhir_id", nullable = false, length = 64)
    private String resourceFhirId;

    @Column(name = "system", length = 255)
    private String system;

    @Column(name = "value", nullable = false, length = 255)
    private String value;

    public ResourceIdentifier() {}

    public ResourceIdentifier(String resourceType, String resourceFhirId, String system, String value) {
        this.resourceType = resourceType;
        this.resourceFhirId = resourceFhirId;
        this.system = system;
        this.value = value;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getResourceType() { return resourceType; }
    public void setResourceType(String resourceType) { this.resourceType = resourceType; }

    public String getResourceFhirId() { return resourceFhirId; }
    public void setResourceFhirId(String resourceFhirId) { this.resourceFhirId = resourceFhirId; }

    public String getSystem() { return system; }
    public void setSystem(String system) { this.system = system; }

    public String getValue() { return value; }
    public void setValue(String value) { this.value = value; }
}
