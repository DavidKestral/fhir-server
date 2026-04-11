package com.prelab.fhir.model;

import jakarta.persistence.*;

@Entity
@Table(name = "activity_definitions", schema = "prelab", indexes = {
    @Index(name = "ix_actdef_name", columnList = "name"),
    @Index(name = "ix_actdef_title", columnList = "title"),
    @Index(name = "ix_actdef_status", columnList = "status")
})
public class ActivityDefinitionEntity extends BaseResourceEntity {

    @Column(name = "name", length = 255)
    private String name;

    @Column(name = "title", length = 255)
    private String title;

    @Column(name = "status", length = 20)
    private String status;

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
}
