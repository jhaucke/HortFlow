package com.github.jhaucke;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

@QuarkusTest
class EmployeeResourceTest {

    @Test
    void shouldPermanentlyDeleteEmployee() {
        long id = createEmployee("Ada", "Lovelace");
        long remainingId = createEmployee("Grace", "Hopper");

        Response response = given()
                .when().delete("/api/employees/{id}", id)
                .then()
                .statusCode(204)
                .extract().response();

        assertTrue(response.body().asString().isEmpty());
        given()
                .when().get("/api/employees")
                .then()
                .statusCode(200)
                .body("find { it.id == " + id + " }", nullValue())
                .body("find { it.id == " + remainingId + " }.firstName", equalTo("Grace"));
    }

    @Test
    void shouldDeleteOnlySelectedEmployeeWhenNamesAreIdentical() {
        long remainingId = createEmployee("Ada", "Lovelace");
        long deletedId = createEmployee("Ada", "Lovelace");

        given()
                .when().delete("/api/employees/{id}", deletedId)
                .then()
                .statusCode(204);

        given()
                .when().get("/api/employees")
                .then()
                .statusCode(200)
                .body("find { it.id == " + remainingId + " }.firstName", equalTo("Ada"))
                .body("find { it.id == " + deletedId + " }", nullValue());
    }

    @Test
    void shouldReturnNotFoundWhenDeletingUnknownEmployee() {
        long id = createEmployee("Ada", "Lovelace");

        given()
                .when().delete("/api/employees/{id}", Long.MAX_VALUE)
                .then()
                .statusCode(404);

        given()
                .when().get("/api/employees")
                .then()
                .statusCode(200)
                .body("find { it.id == " + id + " }.firstName", equalTo("Ada"));
    }

    @Test
    void shouldCreateTrimmedEmployee() {
        Response response = given()
                .contentType(ContentType.JSON)
                .body("""
                        {"firstName":"  Ada  ","lastName":"  Lovelace  "}
                        """)
                .when().post("/api/employees")
                .then()
                .statusCode(201)
                .body("firstName", equalTo("Ada"))
                .body("lastName", equalTo("Lovelace"))
                .extract().response();

        Number id = assertInstanceOf(Number.class, response.jsonPath().get("id"));
        assertTrue(id.longValue() > 0);
        assertEquals("/api/employees/" + id.longValue(),
                URI.create(response.header("Location")).getPath());
        assertEquals(Set.of("id", "firstName", "lastName"), response.jsonPath().getMap("$").keySet());
    }

    @Test
    void shouldUpdateTrimmedEmployee() {
        long id = createEmployee("Ada", "Lovelace");

        given()
                .contentType(ContentType.JSON)
                .body(Map.of("firstName", "  Grace  ", "lastName", "  Hopper  "))
                .when().put("/api/employees/{id}", id)
                .then()
                .statusCode(200)
                .body("id", equalTo((int) id))
                .body("firstName", equalTo("Grace"))
                .body("lastName", equalTo("Hopper"));

        given()
                .when().get("/api/employees")
                .then()
                .statusCode(200)
                .body("find { it.id == " + id + " }.firstName", equalTo("Grace"))
                .body("find { it.id == " + id + " }.lastName", equalTo("Hopper"));
    }

    @Test
    void shouldListUpdatedEmployeesByLastNameFirstNameAndId() {
        String suffix = " " + System.nanoTime();
        long zedId = createEmployee("Zed", "Zulu" + suffix);
        long amyId = createEmployee("Amy", "Beta" + suffix);
        long firstAaronId = createEmployee("Aaron", "Beta" + suffix);
        long secondAaronId = createEmployee("Aaron", "Beta" + suffix);
        long zoeId = createEmployee("Zoe", "Beta" + suffix);
        Set<Long> createdIds = Set.of(zedId, amyId, firstAaronId, secondAaronId, zoeId);

        given()
                .contentType(ContentType.JSON)
                .body(Map.of("firstName", "Zed", "lastName", "Alpha" + suffix))
                .when().put("/api/employees/{id}", zedId)
                .then()
                .statusCode(200);

        List<Map<String, Object>> employees = given()
                .when().get("/api/employees")
                .then()
                .statusCode(200)
                .extract().jsonPath().getList("$");

        List<Long> createdEmployeeIds = employees.stream()
                .filter(employee -> createdIds.contains(((Number) employee.get("id")).longValue()))
                .map(employee -> ((Number) employee.get("id")).longValue())
                .toList();
        assertEquals(List.of(zedId, firstAaronId, secondAaronId, amyId, zoeId), createdEmployeeIds);
    }

    @Test
    void shouldValidateNameLengthAfterTrimming() {
        String firstName = "x".repeat(100);
        given()
                .contentType(ContentType.JSON)
                .body(Map.of("firstName", "  " + firstName + "  ", "lastName", "Lovelace"))
                .when().post("/api/employees")
                .then()
                .statusCode(201)
                .body("firstName", equalTo(firstName))
                .body("lastName", equalTo("Lovelace"));
    }

    @Test
    void shouldListEmployeesByLastNameFirstNameAndId() {
        String suffix = " " + System.nanoTime();
        long amyId = createEmployee("Amy", "Beta" + suffix);
        long zedId = createEmployee("Zed", "Alpha" + suffix);
        long firstAaronId = createEmployee("Aaron", "Beta" + suffix);
        long secondAaronId = createEmployee("Aaron", "Beta" + suffix);
        Set<Long> createdIds = Set.of(amyId, zedId, firstAaronId, secondAaronId);

        List<Map<String, Object>> employees = given()
                .when().get("/api/employees")
                .then()
                .statusCode(200)
                .extract().jsonPath().getList("$");

        List<Map<String, Object>> createdEmployees = employees.stream()
                .filter(employee -> createdIds.contains(((Number) employee.get("id")).longValue()))
                .toList();
        assertEquals(
                List.of(zedId, firstAaronId, secondAaronId, amyId),
                createdEmployees.stream()
                        .map(employee -> ((Number) employee.get("id")).longValue())
                        .toList());
        assertEquals(Set.of("id", "firstName", "lastName"), createdEmployees.getFirst().keySet());
    }

    @Test
    void shouldReturnNotFoundWhenUpdatingUnknownEmployee() {
        given()
                .contentType(ContentType.JSON)
                .body(Map.of("firstName", "Grace", "lastName", "Hopper"))
                .when().put("/api/employees/{id}", Long.MAX_VALUE)
                .then()
                .statusCode(404);
    }

    @ParameterizedTest
    @MethodSource("invalidEmployeeRequests")
    void shouldRejectInvalidNames(String requestBody) {
        given()
                .contentType(ContentType.JSON)
                .body(requestBody)
                .when().post("/api/employees")
                .then()
                .statusCode(400);
    }

    @ParameterizedTest
    @MethodSource("invalidEmployeeRequests")
    void shouldRejectInvalidNamesWhenUpdatingWithoutChangingEmployee(String requestBody) {
        long id = createEmployee("Ada", "Lovelace");

        given()
                .contentType(ContentType.JSON)
                .body(requestBody)
                .when().put("/api/employees/{id}", id)
                .then()
                .statusCode(400);

        given()
                .when().get("/api/employees")
                .then()
                .statusCode(200)
                .body("find { it.id == " + id + " }.firstName", equalTo("Ada"))
                .body("find { it.id == " + id + " }.lastName", equalTo("Lovelace"));
    }

    static Stream<String> invalidEmployeeRequests() {
        return Stream.of(
                "",
                "null",
                "{}",
                "{\"firstName\":\"Ada\"}",
                "{\"lastName\":\"Lovelace\"}",
                "{\"firstName\":null,\"lastName\":\"Lovelace\"}",
                "{\"firstName\":\"Ada\",\"lastName\":null}",
                "{\"firstName\":\"   \",\"lastName\":\"Lovelace\"}",
                "{\"firstName\":\"Ada\",\"lastName\":\"   \"}",
                "{\"firstName\":\"" + "x".repeat(101) + "\",\"lastName\":\"Lovelace\"}",
                "{\"firstName\":\"Ada\",\"lastName\":\"" + "x".repeat(101) + "\"}");
    }

    private static long createEmployee(String firstName, String lastName) {
        Response response = given()
                .contentType(ContentType.JSON)
                .body(Map.of("firstName", firstName, "lastName", lastName))
                .when().post("/api/employees")
                .then()
                .statusCode(201)
                .extract().response();

        return response.jsonPath().getLong("id");
    }
}
