package com.prelab.fhir;

import io.restassured.RestAssured;
import org.junit.jupiter.api.Test;

import static org.hamcrest.Matchers.*;

class ReadIntegrationTest extends IntegrationTestBase {

    @Test
    void r01_read_seeded_patient() {
        RestAssured.given()
            .accept("application/fhir+json")
            .get("/Patient/" + patientId)
            .then()
            .statusCode(200)
            .body("resourceType", equalTo("Patient"))
            .body("id", equalTo(patientId))
            .body("meta.versionId", notNullValue())
            .body("meta.lastUpdated", notNullValue());
    }

    @Test
    void r02_read_nonexistent_returns_404() {
        RestAssured.given()
            .accept("application/fhir+json")
            .get("/Patient/nonexistent")
            .then()
            .statusCode(404)
            .body("resourceType", equalTo("OperationOutcome"))
            .body("issue[0].code", equalTo("not-found"));
    }

    @Test
    void r03_unsupported_resource_type_returns_404() {
        RestAssured.given()
            .accept("application/fhir+json")
            .get("/Observation/123")
            .then()
            .statusCode(404)
            .body("resourceType", equalTo("OperationOutcome"));
    }

    @Test
    void r05_read_returns_etag() {
        RestAssured.given()
            .accept("application/fhir+json")
            .get("/Patient/" + patientId)
            .then()
            .statusCode(200)
            .header("ETag", matchesPattern("W/\"\\d+\""));
    }

    @Test
    void r06_read_returns_fhir_content_type() {
        RestAssured.given()
            .accept("application/fhir+json")
            .get("/Patient/" + patientId)
            .then()
            .statusCode(200)
            .contentType("application/fhir+json");
    }
}
