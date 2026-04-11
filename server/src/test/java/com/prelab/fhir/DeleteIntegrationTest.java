package com.prelab.fhir;

import io.restassured.RestAssured;
import io.restassured.response.Response;
import org.junit.jupiter.api.Test;

import static org.hamcrest.Matchers.*;

class DeleteIntegrationTest extends IntegrationTestBase {

    @Test
    void d01_delete_existing_resource() {
        // Create a resource to delete
        String json = """
            { "resourceType": "Patient", "name": [{"family": "ToDelete"}] }
            """;
        Response resp = RestAssured.given()
            .contentType("application/fhir+json")
            .accept("application/fhir+json")
            .body(json)
            .post("/Patient");
        String id = resp.jsonPath().getString("id");

        RestAssured.given()
            .accept("application/fhir+json")
            .delete("/Patient/" + id)
            .then()
            .statusCode(200);
    }

    @Test
    void d02_get_deleted_returns_410() {
        String json = """
            { "resourceType": "Patient", "name": [{"family": "ToDelete2"}] }
            """;
        Response resp = RestAssured.given()
            .contentType("application/fhir+json")
            .accept("application/fhir+json")
            .body(json)
            .post("/Patient");
        String id = resp.jsonPath().getString("id");

        RestAssured.given().delete("/Patient/" + id);

        RestAssured.given()
            .accept("application/fhir+json")
            .get("/Patient/" + id)
            .then()
            .statusCode(410)
            .body("issue[0].code", equalTo("deleted"));
    }

    @Test
    void d03_delete_nonexistent_is_idempotent() {
        RestAssured.given()
            .accept("application/fhir+json")
            .delete("/Patient/nonexistent-delete-test")
            .then()
            .statusCode(200);
    }
}
