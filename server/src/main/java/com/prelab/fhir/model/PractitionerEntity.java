package com.prelab.fhir.model;

import jakarta.persistence.*;

@Entity
@Table(name = "practitioners", schema = "prelab", indexes = {
    @Index(name = "ix_practitioners_family_name", columnList = "family_name"),
    @Index(name = "ix_practitioners_given_name", columnList = "given_name")
})
public class PractitionerEntity extends BaseResourceEntity {

    @Column(name = "family_name", length = 255)
    private String familyName;

    @Column(name = "given_name", length = 255)
    private String givenName;

    public String getFamilyName() { return familyName; }
    public void setFamilyName(String familyName) { this.familyName = familyName; }

    public String getGivenName() { return givenName; }
    public void setGivenName(String givenName) { this.givenName = givenName; }
}
