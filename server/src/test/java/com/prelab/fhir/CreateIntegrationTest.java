package com.prelab.fhir;

import io.restassured.RestAssured;
import io.restassured.response.Response;
import org.junit.jupiter.api.Test;

import static org.hamcrest.Matchers.*;

class CreateIntegrationTest extends IntegrationTestBase {

    @Test
    void c01_create_valid_patient() {
        String json = """
            {
                "resourceType": "Patient",
                "name": [{"family": "TestCreate", "given": ["Alice"]}],
                "gender": "female"
            }
            """;

        RestAssured.given()
            .contentType("application/fhir+json")
            .accept("application/fhir+json")
            .body(json)
            .post("/Patient")
            .then()
            .statusCode(201)
            .header("Location", notNullValue())
            .body("id", notNullValue())
            .body("meta.versionId", equalTo("1"));
    }

    @Test
    void c02_create_invalid_json() {
        RestAssured.given()
            .contentType("application/fhir+json")
            .accept("application/fhir+json")
            .body("{invalid json")
            .post("/Patient")
            .then()
            .statusCode(400)
            .body("resourceType", equalTo("OperationOutcome"));
    }

    @Test
    void c04_create_type_mismatch() {
        String json = """
            {
                "resourceType": "Practitioner",
                "name": [{"family": "Wrong"}]
            }
            """;

        RestAssured.given()
            .contentType("application/fhir+json")
            .accept("application/fhir+json")
            .body(json)
            .post("/Patient")
            .then()
            .statusCode(400)
            .body("issue[0].code", equalTo("invalid"));
    }

    @Test
    void c05_create_then_read_roundtrip() {
        String json = """
            {
                "resourceType": "Patient",
                "name": [{"family": "Roundtrip", "given": ["Bob"]}]
            }
            """;

        Response createResp = RestAssured.given()
            .contentType("application/fhir+json")
            .accept("application/fhir+json")
            .body(json)
            .post("/Patient");
        createResp.then().statusCode(201);

        String id = createResp.jsonPath().getString("id");

        RestAssured.given()
            .accept("application/fhir+json")
            .get("/Patient/" + id)
            .then()
            .statusCode(200)
            .body("name[0].family", equalTo("Roundtrip"));
    }
}
