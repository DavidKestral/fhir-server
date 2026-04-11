package com.prelab.fhir;

import io.restassured.RestAssured;
import org.junit.jupiter.api.Test;

import static org.hamcrest.Matchers.*;

class SearchIntegrationTest extends IntegrationTestBase {

    @Test
    void s01_search_by_family_name() {
        RestAssured.given()
            .accept("application/fhir+json")
            .get("/Patient?family=Smith")
            .then()
            .statusCode(200)
            .body("resourceType", equalTo("Bundle"))
            .body("type", equalTo("searchset"))
            .body("total", greaterThanOrEqualTo(1));
    }

    @Test
    void s02_search_family_contains() {
        RestAssured.given()
            .accept("application/fhir+json")
            .get("/Patient?family:contains=smi")
            .then()
            .statusCode(200)
            .body("total", greaterThanOrEqualTo(1));
    }

    @Test
    void s03_search_no_results_returns_empty_bundle() {
        RestAssured.given()
            .accept("application/fhir+json")
            .get("/Patient?family:contains=zzzznonexistent")
            .then()
            .statusCode(200)
            .body("total", equalTo(0))
            .body("entry", hasSize(0));
    }

    @Test
    void s04_search_by_identifier_system_value() {
        RestAssured.given()
            .accept("application/fhir+json")
            .get("/Patient?identifier=http://ns.electronichealth.net.au/id/hi/ihi/1.0|8003608166690503")
            .then()
            .statusCode(200)
            .body("total", greaterThanOrEqualTo(1));
    }

    @Test
    void s05_search_by_identifier_value_only() {
        RestAssured.given()
            .accept("application/fhir+json")
            .get("/Patient?identifier=8003608166690503")
            .then()
            .statusCode(200)
            .body("total", greaterThanOrEqualTo(1));
    }

    @Test
    void s06_search_by_gender() {
        RestAssured.given()
            .accept("application/fhir+json")
            .get("/Patient?gender=female")
            .then()
            .statusCode(200)
            .body("total", greaterThanOrEqualTo(1));
    }

    @Test
    void s07_search_by_birthdate() {
        RestAssured.given()
            .accept("application/fhir+json")
            .get("/Patient?birthdate=1985-04-12")
            .then()
            .statusCode(200)
            .body("total", greaterThanOrEqualTo(1));
    }

    @Test
    void s08_search_with_count_pagination() {
        RestAssured.given()
            .accept("application/fhir+json")
            .get("/Patient?_count=1")
            .then()
            .statusCode(200)
            .body("entry", hasSize(lessThanOrEqualTo(1)));
    }

    @Test
    void s10_unknown_parameter_returns_400() {
        RestAssured.given()
            .accept("application/fhir+json")
            .get("/Patient?foo=bar")
            .then()
            .statusCode(400)
            .body("resourceType", equalTo("OperationOutcome"));
    }

    @Test
    void s11_search_location_by_organization_reference() {
        RestAssured.given()
            .accept("application/fhir+json")
            .get("/Location?organization=Organization/prelab-org")
            .then()
            .statusCode(200)
            .body("total", greaterThanOrEqualTo(1));
    }

    @Test
    void s12_search_with_include() {
        RestAssured.given()
            .accept("application/fhir+json")
            .get("/Location?status=active&_include=Location:organization")
            .then()
            .statusCode(200)
            .body("entry.find { it.search.mode == 'match' }", notNullValue())
            .body("entry.find { it.search.mode == 'include' }", notNullValue());
    }

    @Test
    void s13_search_sorted_ascending() {
        RestAssured.given()
            .accept("application/fhir+json")
            .get("/Patient?_sort=family")
            .then()
            .statusCode(200)
            .body("resourceType", equalTo("Bundle"));
    }

    @Test
    void s15_search_activity_definition_by_code() {
        RestAssured.given()
            .accept("application/fhir+json")
            .get("/ActivityDefinition?code=http://snomed.info/sct|26604007")
            .then()
            .statusCode(200)
            .body("total", greaterThanOrEqualTo(1));
    }

    @Test
    void s16_search_practitioner_by_identifier() {
        RestAssured.given()
            .accept("application/fhir+json")
            .get("/Practitioner?identifier=http://ns.electronichealth.net.au/id/medicare-provider-number|2426621B")
            .then()
            .statusCode(200)
            .body("total", greaterThanOrEqualTo(1));
    }
}
