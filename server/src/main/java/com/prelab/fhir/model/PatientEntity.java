package com.prelab.fhir.model;

import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(name = "patients", schema = "prelab", indexes = {
    @Index(name = "ix_patients_family_name", columnList = "family_name"),
    @Index(name = "ix_patients_given_name", columnList = "given_name"),
    @Index(name = "ix_patients_birth_date", columnList = "birth_date"),
    @Index(name = "ix_patients_gender", columnList = "gender")
})
public class PatientEntity extends BaseResourceEntity {

    @Column(name = "family_name", length = 255)
    private String familyName;

    @Column(name = "given_name", length = 255)
    private String givenName;

    @Column(name = "birth_date")
    private LocalDate birthDate;

    @Column(name = "gender", length = 20)
    private String gender;

    public String getFamilyName() { return familyName; }
    public void setFamilyName(String familyName) { this.familyName = familyName; }

    public String getGivenName() { return givenName; }
    public void setGivenName(String givenName) { this.givenName = givenName; }

    public LocalDate getBirthDate() { return birthDate; }
    public void setBirthDate(LocalDate birthDate) { this.birthDate = birthDate; }

    public String getGender() { return gender; }
    public void setGender(String gender) { this.gender = gender; }
}
