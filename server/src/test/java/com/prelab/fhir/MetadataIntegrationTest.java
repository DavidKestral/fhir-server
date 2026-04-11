package com.prelab.fhir;

import io.restassured.RestAssured;
import org.junit.jupiter.api.Test;

import static org.hamcrest.Matchers.*;

class MetadataIntegrationTest extends IntegrationTestBase {

    @Test
    void m01_metadata_returns_capability_statement() {
        RestAssured.given()
            .accept("application/fhir+json")
            .get("/metadata")
            .then()
            .statusCode(200)
            .body("resourceType", equalTo("CapabilityStatement"))
            .body("fhirVersion", equalTo("4.0.1"));
    }

    @Test
    void m02_metadata_lists_all_resource_types() {
        RestAssured.given()
            .accept("application/fhir+json")
            .get("/metadata")
            .then()
            .statusCode(200)
            .body("rest[0].resource.type", hasItems(
                "Patient", "Practitioner", "Organization",
                "Location", "ActivityDefinition", "ServiceRequest"));
    }

    @Test
    void m03_metadata_lists_search_parameters() {
        RestAssured.given()
            .accept("application/fhir+json")
            .get("/metadata")
            .then()
            .statusCode(200)
            .body("rest[0].resource.find { it.type == 'Patient' }.searchParam.name",
                hasItems("family", "given", "birthdate", "identifier", "gender", "_id"));
    }
}
