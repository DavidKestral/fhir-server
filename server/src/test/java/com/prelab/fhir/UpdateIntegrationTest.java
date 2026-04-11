package com.prelab.fhir;

import io.restassured.RestAssured;
import org.junit.jupiter.api.Test;

import static org.hamcrest.Matchers.*;

class UpdateIntegrationTest extends IntegrationTestBase {

    @Test
    void u01_update_existing_increments_version() {
        String json = """
            {
                "resourceType": "Organization",
                "id": "prelab-org",
                "name": "Updated PreLab Name",
                "active": true
            }
            """;

        RestAssured.given()
            .contentType("application/fhir+json")
            .accept("application/fhir+json")
            .body(json)
            .put("/Organization/prelab-org")
            .then()
            .statusCode(200)
            .body("meta.versionId", not(equalTo("1")))
            .body("name", equalTo("Updated PreLab Name"));
    }

    @Test
    void u02_upsert_creates_new_resource() {
        String json = """
            {
                "resourceType": "Organization",
                "id": "new-test-org",
                "name": "Test Org via Upsert",
                "active": true
            }
            """;

        RestAssured.given()
            .contentType("application/fhir+json")
            .accept("application/fhir+json")
            .body(json)
            .put("/Organization/new-test-org")
            .then()
            .statusCode(201)
            .body("id", equalTo("new-test-org"));
    }

    @Test
    void u03_id_mismatch_returns_400() {
        String json = """
            {
                "resourceType": "Patient",
                "id": "wrong-id",
                "name": [{"family": "Mismatch"}]
            }
            """;

        RestAssured.given()
            .contentType("application/fhir+json")
            .accept("application/fhir+json")
            .body(json)
            .put("/Patient/" + patientId)
            .then()
            .statusCode(400)
            .body("issue[0].code", equalTo("invalid"));
    }

    @Test
    void u05_put_is_idempotent() {
        String json = """
            {
                "resourceType": "Organization",
                "id": "prelab-org",
                "name": "PreLab Idempotent",
                "active": true
            }
            """;

        // Send twice
        RestAssured.given()
            .contentType("application/fhir+json")
            .accept("application/fhir+json")
            .body(json)
            .put("/Organization/prelab-org")
            .then()
            .statusCode(200);

        RestAssured.given()
            .contentType("application/fhir+json")
            .accept("application/fhir+json")
            .body(json)
            .put("/Organization/prelab-org")
            .then()
            .statusCode(200);
    }
}
