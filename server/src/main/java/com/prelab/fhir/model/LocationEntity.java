package com.prelab.fhir.model;

import jakarta.persistence.*;

@Entity
@Table(name = "locations", schema = "prelab", indexes = {
    @Index(name = "ix_locations_name", columnList = "name"),
    @Index(name = "ix_locations_status", columnList = "status"),
    @Index(name = "ix_locations_managing_org", columnList = "managing_organization_id")
})
public class LocationEntity extends BaseResourceEntity {

    @Column(name = "name", length = 255)
    private String name;

    @Column(name = "status", length = 20)
    private String status;

    @Column(name = "managing_organization_id", length = 64)
    private String managingOrganizationId;

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getManagingOrganizationId() { return managingOrganizationId; }
    public void setManagingOrganizationId(String managingOrganizationId) { this.managingOrganizationId = managingOrganizationId; }
}
