package com.prelab.fhir;

import io.restassured.RestAssured;
import org.junit.jupiter.api.Test;

import static org.hamcrest.Matchers.*;

class ErrorHandlingIntegrationTest extends IntegrationTestBase {

    @Test
    void e02_patch_returns_405() {
        RestAssured.given()
            .contentType("application/fhir+json")
            .accept("application/fhir+json")
            .body("{}")
            .patch("/Patient/" + patientId)
            .then()
            .statusCode(405)
            .body("resourceType", equalTo("OperationOutcome"));
    }

    @Test
    void e04_path_traversal_rejected() {
        RestAssured.given()
            .accept("application/fhir+json")
            .get("/Patient/..%2F..%2Fetc%2Fpasswd")
            .then()
            .statusCode(400);
    }
}
