package com.prelab.fhir.model;

import jakarta.persistence.*;

@Entity
@Table(name = "organizations", schema = "prelab", indexes = {
    @Index(name = "ix_organizations_name", columnList = "name"),
    @Index(name = "ix_organizations_active", columnList = "active")
})
public class OrganizationEntity extends BaseResourceEntity {

    @Column(name = "name", length = 255)
    private String name;

    @Column(name = "active")
    private Boolean active;

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public Boolean getActive() { return active; }
    public void setActive(Boolean active) { this.active = active; }
}
