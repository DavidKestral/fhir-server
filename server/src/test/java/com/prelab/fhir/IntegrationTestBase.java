package com.prelab.fhir;

import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.TestInstance;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
public abstract class IntegrationTestBase {

    @LocalServerPort
    protected int port;

    protected String patientId;
    protected String practitionerId;
    protected String locationId;
    protected String activityDefinitionId;

    @BeforeAll
    void setUp() {
        RestAssured.port = port;
        RestAssured.basePath = "/fhir";

        // Seed in order: Organization first (referenced by Location), then others
        seedOrganization();
        patientId = seedResource("Patient", "patient.json");
        practitionerId = seedResource("Practitioner", "practitioner.json");
        locationId = seedResource("Location", "location.json");
        activityDefinitionId = seedResource("ActivityDefinition", "activity-definition-fbc.json");
    }

    private void seedOrganization() {
        String json = readSeedFile("organization.json");
        RestAssured.given()
            .contentType("application/fhir+json")
            .accept("application/fhir+json")
            .body(json)
            .put("/Organization/prelab-org")
            .then()
            .statusCode(201);
    }

    private String seedResource(String resourceType, String filename) {
        String json = readSeedFile(filename);
        Response response = RestAssured.given()
            .contentType("application/fhir+json")
            .accept("application/fhir+json")
            .body(json)
            .post("/" + resourceType);
        response.then().statusCode(201);
        return response.jsonPath().getString("id");
    }

    private String readSeedFile(String filename) {
        try {
            // Try multiple paths to find the seed directory
            Path[] candidates = {
                Paths.get("../seed", filename),
                Paths.get("seed", filename),
                Paths.get("../../seed", filename),
            };
            for (Path p : candidates) {
                if (Files.exists(p)) {
                    return Files.readString(p);
                }
            }
            throw new RuntimeException("Seed file not found: " + filename);
        } catch (IOException e) {
            throw new RuntimeException("Failed to read seed file: " + filename, e);
        }
    }
}
