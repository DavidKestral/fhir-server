package com.prelab.fhir.model;

import jakarta.persistence.*;

@Entity
@Table(name = "service_requests", schema = "prelab", indexes = {
    @Index(name = "ix_svcreq_status", columnList = "status"),
    @Index(name = "ix_svcreq_intent", columnList = "intent"),
    @Index(name = "ix_svcreq_patient", columnList = "patient_reference"),
    @Index(name = "ix_svcreq_requester", columnList = "requester_reference")
})
public class ServiceRequestEntity extends BaseResourceEntity {

    @Column(name = "status", length = 20)
    private String status;

    @Column(name = "intent", length = 20)
    private String intent;

    @Column(name = "patient_reference", length = 64)
    private String patientReference;

    @Column(name = "requester_reference", length = 64)
    private String requesterReference;

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getIntent() { return intent; }
    public void setIntent(String intent) { this.intent = intent; }

    public String getPatientReference() { return patientReference; }
    public void setPatientReference(String patientReference) { this.patientReference = patientReference; }

    public String getRequesterReference() { return requesterReference; }
    public void setRequesterReference(String requesterReference) { this.requesterReference = requesterReference; }
}
