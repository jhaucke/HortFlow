package com.github.jhaucke;

import io.quarkus.test.junit.DisabledOnIntegrationTest;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;

@QuarkusTest
class MonthlyWorkingTimeTargetResourceTest {

    @Test
    void shouldCreateAndReadCurrentMonthTarget() {
        long id = createEmployee("Ada", "Lovelace");
        String month = YearMonth.now().toString();

        given()
                .contentType(ContentType.JSON)
                .body(Map.of("weeklyHours", 37.5))
                .when().put("/api/employees/{id}/monthly-working-time-targets/{month}", id, month)
                .then()
                .statusCode(201)
                .body("employeeId", equalTo((int) id))
                .body("month", equalTo(month))
                .body("weeklyHours", equalTo(37.5f));

        given()
                .when().get("/api/monthly-working-time-targets?month={month}", month)
                .then()
                .statusCode(200)
                .body("month", equalTo(month))
                .body("editable", equalTo(true))
                .body("employees.find { it.id == " + id + " }.weeklyHours", equalTo(37.5f));
    }

    @Test
    void shouldReplaceCurrentMonthTarget() {
        long id = createEmployee("Ada", "Lovelace");
        String month = YearMonth.now().toString();
        putTarget(id, month, 20).statusCode(201);

        putTarget(id, month, 40)
                .statusCode(200)
                .body("employeeId", equalTo((int) id))
                .body("month", equalTo(month))
                .body("weeklyHours", equalTo(40f));

        given()
                .when().get("/api/monthly-working-time-targets?month={month}", month)
                .then()
                .statusCode(200)
                .body("employees.findAll { it.id == " + id + " }.size()", equalTo(1))
                .body("employees.find { it.id == " + id + " }.weeklyHours", equalTo(40f));
    }

    @ParameterizedTest
    @MethodSource("validWeeklyHours")
    void shouldAcceptWeeklyHoursBoundariesAndPrecision(String weeklyHours, double expected) {
        long id = createEmployee("Ada", "Lovelace");
        String month = YearMonth.now().toString();

        Response response = given()
                .contentType(ContentType.JSON)
                .body("{\"weeklyHours\":" + weeklyHours + "}")
                .when().put("/api/employees/{id}/monthly-working-time-targets/{month}", id, month)
                .then()
                .statusCode(201)
                .extract().response();

        assertEquals(expected, response.jsonPath().getDouble("weeklyHours"), 0.000001);
    }

    @ParameterizedTest
    @MethodSource("invalidTargetRequests")
    void shouldRejectInvalidWeeklyHours(String requestBody) {
        long id = createEmployee("Ada", "Lovelace");

        given()
                .contentType(ContentType.JSON)
                .body(requestBody)
                .when().put("/api/employees/{id}/monthly-working-time-targets/{month}",
                        id, YearMonth.now().toString())
                .then()
                .statusCode(400);
    }

    static Stream<org.junit.jupiter.params.provider.Arguments> validWeeklyHours() {
        return Stream.of(
                org.junit.jupiter.params.provider.Arguments.of("0", 0.0),
                org.junit.jupiter.params.provider.Arguments.of("50", 50.0),
                org.junit.jupiter.params.provider.Arguments.of("0.01", 0.01),
                org.junit.jupiter.params.provider.Arguments.of("49.99", 49.99),
                org.junit.jupiter.params.provider.Arguments.of("5e1", 50.0),
                org.junit.jupiter.params.provider.Arguments.of("0e1", 0.0));
    }

    static Stream<String> invalidTargetRequests() {
        return Stream.of(
                "",
                "null",
                "{}",
                "{\"weeklyHours\":null}",
                "{\"weeklyHours\":-0.01}",
                "{\"weeklyHours\":50.01}",
                "{\"weeklyHours\":1.001}",
                "{\"weeklyHours\":1.2345}",
                "{\"weeklyHours\":1.230}",
                "{\"weeklyHours\":1.2300}",
                "{\"weeklyHours\":0.000}",
                "{\"weeklyHours\":0.0100000000000000000000000000000000000001}",
                "{\"weeklyHours\":1e2}",
                "{\"weeklyHours\":1e-3}",
                "{\"weeklyHours\":[]}",
                "{\"weeklyHours\":{}}",
                "{\"weeklyHours\":\"40\"}",
                "{\"weeklyHours\":true}");
    }

    @ParameterizedTest
    @MethodSource("invalidMonths")
    void shouldRejectInvalidMonthsForReadsAndWrites(String month) {
        long id = createEmployee("Ada", "Lovelace");

        given()
                .when().get("/api/monthly-working-time-targets?month={month}", month)
                .then()
                .statusCode(400);
        given()
                .contentType(ContentType.JSON)
                .body(Map.of("weeklyHours", 20))
                .when().put("/api/employees/{id}/monthly-working-time-targets/{month}", id, month)
                .then()
                .statusCode(400);
        deleteTarget(id, month).statusCode(400);
    }

    static Stream<String> invalidMonths() {
        return Stream.of(
                "2026-2",
                "2026-02-01",
                "26-02",
                "2026-00",
                "2026-13",
                "0000-01",
                "abcd-ef",
                " 2026-02",
                "2026-02 ");
    }

    @Test
    void shouldRejectMissingMonthForMutations() {
        long id = createEmployee("Ada", "Lovelace");

        given()
                .contentType(ContentType.JSON)
                .body(Map.of("weeklyHours", 20))
                .when().put("/api/employees/{id}/monthly-working-time-targets", id)
                .then()
                .statusCode(400);
        given()
                .when().delete("/api/employees/{id}/monthly-working-time-targets", id)
                .then()
                .statusCode(400);
    }

    @Test
    void shouldUseServerLocalCurrentMonthWhenMonthIsOmitted() {
        given()
                .when().get("/api/monthly-working-time-targets")
                .then()
                .statusCode(200)
                .body("month", equalTo(YearMonth.now().toString()))
                .body("editable", equalTo(true));
    }

    @Test
    void shouldMarkOnlyPastMonthsAsNotEditable() {
        String pastMonth = YearMonth.now().minusMonths(1).toString();
        String futureMonth = YearMonth.now().plusMonths(1).toString();

        given()
                .when().get("/api/monthly-working-time-targets?month={month}", pastMonth)
                .then()
                .statusCode(200)
                .body("month", equalTo(pastMonth))
                .body("editable", equalTo(false));
        given()
                .when().get("/api/monthly-working-time-targets?month={month}",
                        YearMonth.now().toString())
                .then()
                .statusCode(200)
                .body("editable", equalTo(true));
        given()
                .when().get("/api/monthly-working-time-targets?month={month}", futureMonth)
                .then()
                .statusCode(200)
                .body("month", equalTo(futureMonth))
                .body("editable", equalTo(true));
    }

    @Test
    void shouldDistinguishMissingTargetFromConfiguredZero() {
        long missingId = createEmployee("Ada", "Lovelace");
        long zeroId = createEmployee("Grace", "Hopper");
        String month = YearMonth.now().toString();
        putTarget(zeroId, month, 0).statusCode(201);

        given()
                .when().get("/api/monthly-working-time-targets?month={month}", month)
                .then()
                .statusCode(200)
                .body("employees.find { it.id == " + missingId + " }.weeklyHours", nullValue())
                .body("employees.find { it.id == " + zeroId + " }.weeklyHours", equalTo(0.0f));
    }

    @Test
    void shouldListEveryEmployeeInDeterministicOrder() {
        String suffix = " " + System.nanoTime();
        long amyId = createEmployee("Amy", "Beta" + suffix);
        long zedId = createEmployee("Zed", "Alpha" + suffix);
        long firstAaronId = createEmployee("Aaron", "Beta" + suffix);
        long secondAaronId = createEmployee("Aaron", "Beta" + suffix);
        Set<Long> createdIds = Set.of(amyId, zedId, firstAaronId, secondAaronId);
        String month = YearMonth.now().plusMonths(1).toString();
        putTarget(amyId, month, 12.25).statusCode(201);

        List<Map<String, Object>> employees = given()
                .when().get("/api/monthly-working-time-targets?month={month}", month)
                .then()
                .statusCode(200)
                .extract().jsonPath().getList("employees");

        List<Map<String, Object>> createdEmployees = employees.stream()
                .filter(employee -> createdIds.contains(((Number) employee.get("id")).longValue()))
                .toList();
        assertEquals(
                List.of(zedId, firstAaronId, secondAaronId, amyId),
                createdEmployees.stream()
                        .map(employee -> ((Number) employee.get("id")).longValue())
                        .toList());
        assertEquals(Set.of("id", "firstName", "lastName", "weeklyHours"),
                createdEmployees.getFirst().keySet());
    }

    @Test
    void shouldKeepTargetsIndependentBetweenMonths() {
        long id = createEmployee("Ada", "Lovelace");
        String currentMonth = YearMonth.now().toString();
        String futureMonth = YearMonth.now().plusMonths(1).toString();
        putTarget(id, currentMonth, 20).statusCode(201);
        putTarget(id, futureMonth, 35).statusCode(201);

        putTarget(id, futureMonth, 45).statusCode(200);

        given()
                .when().get("/api/monthly-working-time-targets?month={month}", currentMonth)
                .then()
                .statusCode(200)
                .body("employees.find { it.id == " + id + " }.weeklyHours", equalTo(20.0f));
        given()
                .when().get("/api/monthly-working-time-targets?month={month}", futureMonth)
                .then()
                .statusCode(200)
                .body("employees.find { it.id == " + id + " }.weeklyHours", equalTo(45.0f));
    }

    @Test
    void shouldRemoveCurrentTargetIdempotently() {
        long id = createEmployee("Ada", "Lovelace");
        String month = YearMonth.now().toString();
        putTarget(id, month, 20).statusCode(201);

        deleteTarget(id, month).statusCode(204);
        deleteTarget(id, month).statusCode(204);

        given()
                .when().get("/api/monthly-working-time-targets?month={month}", month)
                .then()
                .statusCode(200)
                .body("employees.find { it.id == " + id + " }.weeklyHours", nullValue());
    }

    @Test
    void shouldRemoveFutureTargetWithoutChangingCurrentMonth() {
        long id = createEmployee("Ada", "Lovelace");
        String currentMonth = YearMonth.now().toString();
        String futureMonth = YearMonth.now().plusMonths(1).toString();
        putTarget(id, currentMonth, 20).statusCode(201);
        putTarget(id, futureMonth, 35).statusCode(201);

        deleteTarget(id, futureMonth).statusCode(204);

        given()
                .when().get("/api/monthly-working-time-targets?month={month}", currentMonth)
                .then()
                .statusCode(200)
                .body("employees.find { it.id == " + id + " }.weeklyHours", equalTo(20.0f));
        given()
                .when().get("/api/monthly-working-time-targets?month={month}", futureMonth)
                .then()
                .statusCode(200)
                .body("employees.find { it.id == " + id + " }.weeklyHours", nullValue());
    }

    @Test
    void shouldRejectMutationsForPastMonths() {
        long id = createEmployee("Ada", "Lovelace");
        String pastMonth = YearMonth.now().minusMonths(1).toString();

        putTarget(id, pastMonth, 40).statusCode(400);
        deleteTarget(id, pastMonth).statusCode(400);

        given()
                .when().get("/api/monthly-working-time-targets?month={month}", pastMonth)
                .then()
                .statusCode(200)
                .body("editable", equalTo(false))
                .body("employees.find { it.id == " + id + " }.weeklyHours", nullValue());
    }

    @Test
    void shouldReturnNotFoundForTargetsOfUnknownEmployee() {
        String month = YearMonth.now().toString();

        putTarget(Long.MAX_VALUE, month, 20).statusCode(404);
        deleteTarget(Long.MAX_VALUE, month).statusCode(404);
    }

    @Test
    void shouldProtectEmployeeWithCurrentTargetFromDeletion() {
        long id = createEmployee("Ada", "Lovelace");
        putTarget(id, YearMonth.now().toString(), 20).statusCode(201);

        given()
                .when().delete("/api/employees/{id}", id)
                .then()
                .statusCode(409);

        given()
                .when().get("/api/employees")
                .then()
                .statusCode(200)
                .body("find { it.id == " + id + " }.firstName", equalTo("Ada"));
    }

    @Test
    void shouldDeleteEmployeeAfterItsOnlyTargetIsRemoved() {
        long id = createEmployee("Ada", "Lovelace");
        String month = YearMonth.now().toString();
        putTarget(id, month, 20).statusCode(201);
        deleteTarget(id, month).statusCode(204);

        given()
                .when().delete("/api/employees/{id}", id)
                .then()
                .statusCode(204);
    }

    @Test
    @DisabledOnIntegrationTest("Covered by the isolated packaged historical-target test")
    void shouldRetainHistoricalTargetAndProtectEmployeeAfterMonthChanges() {
        long id = createEmployee("Ada", "Lovelace");
        String month = YearMonth.now().toString();
        putTarget(id, month, 20).statusCode(201);
        TestClock.advanceMonths(1);
        try {
            putTarget(id, month, 40).statusCode(400);
            deleteTarget(id, month).statusCode(400);

            given()
                    .when().get("/api/monthly-working-time-targets?month={month}", month)
                    .then()
                    .statusCode(200)
                    .body("editable", equalTo(false))
                    .body("employees.find { it.id == " + id + " }.weeklyHours", equalTo(20.0f));
            given()
                    .when().delete("/api/employees/{id}", id)
                    .then()
                    .statusCode(409);
        } finally {
            TestClock.reset();
        }
    }

    @Test
    void shouldRetainTargetsWhenEmployeeIsRenamedAndStartNewEmployeesWithoutTargets() {
        long id = createEmployee("Ada", "Lovelace");
        String month = YearMonth.now().toString();
        putTarget(id, month, 20).statusCode(201);

        given()
                .contentType(ContentType.JSON)
                .body(Map.of("firstName", "Grace", "lastName", "Hopper"))
                .when().put("/api/employees/{id}", id)
                .then()
                .statusCode(200);
        long newId = createEmployee("New", "Employee");

        given()
                .when().get("/api/monthly-working-time-targets?month={month}", month)
                .then()
                .statusCode(200)
                .body("employees.find { it.id == " + id + " }.firstName", equalTo("Grace"))
                .body("employees.find { it.id == " + id + " }.lastName", equalTo("Hopper"))
                .body("employees.find { it.id == " + id + " }.weeklyHours", equalTo(20.0f))
                .body("employees.find { it.id == " + newId + " }.weeklyHours", nullValue());
    }

    private static io.restassured.response.ValidatableResponse deleteTarget(long id, String month) {
        return given()
                .when().delete("/api/employees/{id}/monthly-working-time-targets/{month}", id, month)
                .then();
    }

    private static io.restassured.response.ValidatableResponse putTarget(
            long id, String month, double weeklyHours) {
        return given()
                .contentType(ContentType.JSON)
                .body(Map.of("weeklyHours", weeklyHours))
                .when().put("/api/employees/{id}/monthly-working-time-targets/{month}", id, month)
                .then();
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
