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
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

@QuarkusTest
class EmployeeResourceTest {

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

    static Stream<String> invalidEmployeeRequests() {
        return Stream.of(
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
