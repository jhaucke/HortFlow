package com.github.jhaucke;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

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
class EmployeeEventResourceTest {

    @Test
    void shouldCreateReadAndDeleteAllDayEmployeeEvent() {
        long employeeId = createEmployee("Ada", "Lovelace");

        Response response = given()
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "employeeId", employeeId,
                        "type", "vacation",
                        "startDate", "2027-02-01",
                        "endDate", "2027-02-03",
                        "allDay", true))
                .when().post("/api/employee-events")
                .then()
                .statusCode(201)
                .body("employeeId", equalTo((int) employeeId))
                .body("type", equalTo("vacation"))
                .body("startDate", equalTo("2027-02-01"))
                .body("endDate", equalTo("2027-02-03"))
                .body("allDay", equalTo(true))
                .body("startTime", nullValue())
                .body("endTime", nullValue())
                .body("note", nullValue())
                .extract().response();

        Number id = assertInstanceOf(Number.class, response.jsonPath().get("id"));
        assertTrue(id.longValue() > 0);
        assertEquals("/api/employee-events/" + id.longValue(),
                URI.create(response.header("Location")).getPath());
        assertEquals(Set.of("id", "employeeId", "type", "startDate", "endDate", "allDay",
                "startTime", "endTime", "note"), response.jsonPath().getMap("$").keySet());

        given()
                .when().get("/api/employee-events/{id}", id.longValue())
                .then()
                .statusCode(200)
                .body("id", equalTo(id.intValue()))
                .body("employeeId", equalTo((int) employeeId));

        given()
                .when().delete("/api/employee-events/{id}", id.longValue())
                .then()
                .statusCode(204)
                .body(equalTo(""));

        given()
                .when().get("/api/employee-events/{id}", id.longValue())
                .then()
                .statusCode(404);
    }

    @Test
    void shouldFullyReplaceTimedMultiDayEmployeeEvent() {
        long firstEmployeeId = createEmployee("Ada", "Lovelace");
        long secondEmployeeId = createEmployee("Grace", "Hopper");
        long id = given()
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "employeeId", firstEmployeeId,
                        "type", "appointment",
                        "startDate", "2027-03-01",
                        "endDate", "2027-03-01",
                        "allDay", false,
                        "startTime", "09:15",
                        "endTime", "10:45",
                        "note", "  Initial note  "))
                .when().post("/api/employee-events")
                .then()
                .statusCode(201)
                .body("startTime", equalTo("09:15"))
                .body("endTime", equalTo("10:45"))
                .body("note", equalTo("Initial note"))
                .extract().jsonPath().getLong("id");

        given()
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "employeeId", secondEmployeeId,
                        "type", "training",
                        "startDate", "2027-03-02",
                        "endDate", "2027-03-03",
                        "allDay", false,
                        "startTime", "23:30",
                        "endTime", "01:15",
                        "note", "   "))
                .when().put("/api/employee-events/{id}", id)
                .then()
                .statusCode(200)
                .body("id", equalTo((int) id))
                .body("employeeId", equalTo((int) secondEmployeeId))
                .body("type", equalTo("training"))
                .body("startDate", equalTo("2027-03-02"))
                .body("endDate", equalTo("2027-03-03"))
                .body("allDay", equalTo(false))
                .body("startTime", equalTo("23:30"))
                .body("endTime", equalTo("01:15"))
                .body("note", nullValue());

        given()
                .when().get("/api/employee-events/{id}", id)
                .then()
                .statusCode(200)
                .body("employeeId", equalTo((int) secondEmployeeId))
                .body("type", equalTo("training"))
                .body("startTime", equalTo("23:30"))
                .body("endTime", equalTo("01:15"))
                .body("note", nullValue());
    }

    @Test
    void shouldListEveryEventOverlappingInclusiveRange() {
        long employeeId = createEmployee("Range", "Employee");
        long beforeId = createEvent(employeeId, "2032-01-01", "2032-01-09");
        long endsOnFromId = createEvent(employeeId, "2032-01-08", "2032-01-10");
        long startsOnFromId = createEvent(employeeId, "2032-01-10", "2032-01-12");
        long spanningId = createEvent(employeeId, "2032-01-01", "2032-01-31");
        long insideId = createEvent(employeeId, "2032-01-13", "2032-01-14");
        long endsOnToId = createEvent(employeeId, "2032-01-18", "2032-01-20");
        long startsOnToId = createEvent(employeeId, "2032-01-20", "2032-01-22");
        long afterId = createEvent(employeeId, "2032-01-21", "2032-01-25");
        Set<Long> createdIds = Set.of(beforeId, endsOnFromId, startsOnFromId, spanningId, insideId,
                endsOnToId, startsOnToId, afterId);

        List<Map<String, Object>> events = given()
                .when().get("/api/employee-events?from=2032-01-10&to=2032-01-20")
                .then()
                .statusCode(200)
                .extract().jsonPath().getList("$");

        Set<Long> matchingIds = events.stream()
                .map(event -> ((Number) event.get("id")).longValue())
                .filter(createdIds::contains)
                .collect(java.util.stream.Collectors.toSet());
        assertEquals(Set.of(endsOnFromId, startsOnFromId, spanningId, insideId,
                endsOnToId, startsOnToId), matchingIds);
    }

    @ParameterizedTest
    @MethodSource("invalidRanges")
    void shouldRejectMissingMalformedAndReversedRanges(String query) {
        given()
                .when().get("/api/employee-events" + query)
                .then()
                .statusCode(400);
    }

    static Stream<String> invalidRanges() {
        return Stream.of(
                "",
                "?from=2032-01-01",
                "?to=2032-01-31",
                "?from=2032-1-01&to=2032-01-31",
                "?from=2032-01-01&to=2032-1-31",
                "?from=2032-02-30&to=2032-03-01",
                "?from=2032-01-01&to=2032-02-30",
                "?from=%202032-01-01&to=2032-01-31",
                "?from=2032-01-01T00:00:00&to=2032-01-31",
                "?from=2032-01-02&to=2032-01-01");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "vacation", "sick", "sick_child", "training", "appointment",
            "compensatory_time_off", "other" })
    void shouldSupportEveryEmployeeEventType(String type) {
        long employeeId = createEmployee("Typed", "Employee");

        given()
                .contentType(ContentType.JSON)
                .body("""
                        {"employeeId":%d,"type":"%s","startDate":"2027-04-01",
                        "endDate":"2027-04-01","allDay":true}
                        """.formatted(employeeId, type))
                .when().post("/api/employee-events")
                .then()
                .statusCode(201)
                .body("type", equalTo(type));
    }

    @Test
    void shouldAcceptTrimmedNoteAtLengthBoundary() {
        long employeeId = createEmployee("Note", "Employee");
        String note = "x".repeat(1000);

        given()
                .contentType(ContentType.JSON)
                .body("""
                        {"employeeId":%d,"type":"other","startDate":"2027-04-01",
                        "endDate":"2027-04-01","allDay":true,"note":"  %s  "}
                        """.formatted(employeeId, note))
                .when().post("/api/employee-events")
                .then()
                .statusCode(201)
                .body("note", equalTo(note));
    }

    @Test
    void shouldAllowOverlappingEmployeeEventsForSameEmployee() {
        long employeeId = createEmployee("Overlap", "Employee");
        long firstId = createEvent(employeeId, "2027-06-01", "2027-06-10");
        long secondId = createEvent(employeeId, "2027-06-05", "2027-06-15");

        given()
                .when().get("/api/employee-events?from=2027-06-05&to=2027-06-05")
                .then()
                .statusCode(200)
                .body("findAll { it.id == " + firstId + " || it.id == " + secondId + " }.size()",
                        equalTo(2));
    }

    @Test
    void shouldEditAndDeletePastEmployeeEvent() {
        long employeeId = createEmployee("Past", "Employee");
        long id = createEvent(employeeId, "2000-01-01", "2000-01-02");

        given()
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "employeeId", employeeId,
                        "type", "sick",
                        "startDate", "2000-01-01",
                        "endDate", "2000-01-03",
                        "allDay", true))
                .when().put("/api/employee-events/{id}", id)
                .then()
                .statusCode(200)
                .body("type", equalTo("sick"))
                .body("endDate", equalTo("2000-01-03"));
        given()
                .when().delete("/api/employee-events/{id}", id)
                .then()
                .statusCode(204);
    }

    @Test
    void shouldProtectEmployeeWithEventFromDeletionUntilEventIsRemoved() {
        long employeeId = createEmployee("Protected", "Employee");
        long eventId = createEvent(employeeId, "2027-07-01", "2027-07-02");

        Response conflict = given()
                .when().delete("/api/employees/{id}", employeeId)
                .then()
                .statusCode(409)
                .extract().response();
        assertTrue(conflict.body().asString().isEmpty());
        given()
                .when().get("/api/employee-events/{id}", eventId)
                .then().statusCode(200);

        given()
                .when().delete("/api/employee-events/{id}", eventId)
                .then().statusCode(204);
        given()
                .when().delete("/api/employees/{id}", employeeId)
                .then().statusCode(204);
    }

    @Test
    void shouldRetainTargetProtectionWhenEmployeeAlsoHasEvents() {
        long employeeId = createEmployee("Target", "Employee");
        long eventId = createEvent(employeeId, "2027-07-01", "2027-07-02");
        String currentMonth = java.time.YearMonth.now().toString();
        given()
                .contentType(ContentType.JSON)
                .body(Map.of("weeklyHours", 20))
                .when().put("/api/employees/{id}/monthly-working-time-targets/{month}",
                        employeeId, currentMonth)
                .then().statusCode(201);

        Response combinedConflict = given()
                .when().delete("/api/employees/{id}", employeeId)
                .then().statusCode(409)
                .extract().response();
        assertTrue(combinedConflict.body().asString().isEmpty());
        given()
                .when().delete("/api/employee-events/{id}", eventId)
                .then().statusCode(204);
        Response targetConflict = given()
                .when().delete("/api/employees/{id}", employeeId)
                .then().statusCode(409)
                .extract().response();
        assertTrue(targetConflict.body().asString().isEmpty());

        given()
                .when().delete("/api/employees/{id}/monthly-working-time-targets/{month}",
                        employeeId, currentMonth)
                .then().statusCode(204);
        given()
                .when().delete("/api/employees/{id}", employeeId)
                .then().statusCode(204);
    }

    @Test
    void shouldStoreNullTimesForAllDayEmployeeEvent() {
        long employeeId = createEmployee("All day", "Employee");

        given()
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "employeeId", employeeId,
                        "type", "vacation",
                        "startDate", "2027-05-01",
                        "endDate", "2027-05-02",
                        "allDay", true,
                        "startTime", "09:00",
                        "endTime", "17:00"))
                .when().post("/api/employee-events")
                .then()
                .statusCode(201)
                .body("startTime", nullValue())
                .body("endTime", nullValue());
    }

    @ParameterizedTest
    @MethodSource("validTimedEvents")
    void shouldAcceptValidTimedEmployeeEvents(String requestBody) {
        long employeeId = createEmployee("Timed", "Employee");

        given()
                .contentType(ContentType.JSON)
                .body(requestBody.replace("EMPLOYEE_ID", Long.toString(employeeId)))
                .when().post("/api/employee-events")
                .then()
                .statusCode(201);
    }

    static Stream<String> validTimedEvents() {
        return Stream.of(
                timedEvent("2027-05-01", "2027-05-01", "00:00", "00:01"),
                timedEvent("2027-05-01", "2027-05-01", "23:58", "23:59"),
                timedEvent("2027-05-01", "2027-05-02", "23:59", "00:00"),
                timedEvent("2027-05-01", "2027-05-02", "12:00", "12:00"),
                timedEvent("2027-05-01", "2027-05-02", "12:00", "11:59"));
    }

    @ParameterizedTest
    @MethodSource("invalidTimedEvents")
    void shouldRejectInvalidTimedEmployeeEvents(String requestBody) {
        long employeeId = createEmployee("Timed", "Employee");

        given()
                .contentType(ContentType.JSON)
                .body(requestBody.replace("EMPLOYEE_ID", Long.toString(employeeId)))
                .when().post("/api/employee-events")
                .then()
                .statusCode(400);
    }

    static Stream<String> invalidTimedEvents() {
        return Stream.of(
                timedEvent("2027-05-01", "2027-05-01", null, "10:00"),
                timedEvent("2027-05-01", "2027-05-01", "09:00", null),
                timedEvent("2027-05-01", "2027-05-01", null, null),
                timedEvent("2027-05-01", "2027-05-01", "9:00", "10:00"),
                timedEvent("2027-05-01", "2027-05-01", "09:00", "10:0"),
                timedEvent("2027-05-01", "2027-05-01", "09:00:00", "10:00"),
                timedEvent("2027-05-01", "2027-05-01", "24:00", "10:00"),
                timedEvent("2027-05-01", "2027-05-01", "09:60", "10:00"),
                timedEvent("2027-05-01", "2027-05-01", " 09:00", "10:00"),
                timedEvent("2027-05-01", "2027-05-01", "09:00", "10:00 "),
                timedEvent("2027-05-01", "2027-05-01", "09:00", "09:00"),
                timedEvent("2027-05-01", "2027-05-01", "10:00", "09:59"));
    }

    private static String timedEvent(
            String startDate, String endDate, String startTime, String endTime) {
        return """
                {"employeeId":EMPLOYEE_ID,"type":"appointment","startDate":"%s",
                "endDate":"%s","allDay":false,"startTime":%s,"endTime":%s}
                """.formatted(startDate, endDate, jsonNullableString(startTime),
                jsonNullableString(endTime));
    }

    private static String jsonNullableString(String value) {
        return value == null ? "null" : "\"" + value + "\"";
    }

    @ParameterizedTest
    @MethodSource("invalidEmployeeEventRequests")
    void shouldRejectInvalidEmployeeEventRequests(String requestBody) {
        long employeeId = createEmployee("Invalid", "Employee");

        given()
                .contentType(ContentType.JSON)
                .body(requestBody.replace("EMPLOYEE_ID", Long.toString(employeeId)))
                .when().post("/api/employee-events")
                .then()
                .statusCode(400);
    }

    @ParameterizedTest
    @MethodSource("invalidEmployeeEventRequests")
    void shouldRejectInvalidUpdatesWithoutChangingEmployeeEvent(String requestBody) {
        long employeeId = createEmployee("Invalid", "Employee");
        long id = createEvent(employeeId, "2027-04-01", "2027-04-02");

        given()
                .contentType(ContentType.JSON)
                .body(requestBody.replace("EMPLOYEE_ID", Long.toString(employeeId)))
                .when().put("/api/employee-events/{id}", id)
                .then()
                .statusCode(400);

        given()
                .when().get("/api/employee-events/{id}", id)
                .then()
                .statusCode(200)
                .body("employeeId", equalTo((int) employeeId))
                .body("type", equalTo("vacation"))
                .body("startDate", equalTo("2027-04-01"))
                .body("endDate", equalTo("2027-04-02"))
                .body("allDay", equalTo(true));
    }

    static Stream<String> invalidEmployeeEventRequests() {
        return Stream.of(
                "",
                "null",
                "{}",
                "{\"type\":\"other\",\"startDate\":\"2027-04-01\","
                        + "\"endDate\":\"2027-04-01\",\"allDay\":true}",
                "{\"employeeId\":null,\"type\":\"other\",\"startDate\":\"2027-04-01\","
                        + "\"endDate\":\"2027-04-01\",\"allDay\":true}",
                "{\"employeeId\":EMPLOYEE_ID,\"startDate\":\"2027-04-01\","
                        + "\"endDate\":\"2027-04-01\",\"allDay\":true}",
                "{\"employeeId\":EMPLOYEE_ID,\"type\":null,\"startDate\":\"2027-04-01\","
                        + "\"endDate\":\"2027-04-01\",\"allDay\":true}",
                "{\"employeeId\":EMPLOYEE_ID,\"type\":\"holiday\",\"startDate\":\"2027-04-01\","
                        + "\"endDate\":\"2027-04-01\",\"allDay\":true}",
                "{\"employeeId\":EMPLOYEE_ID,\"type\":\"VACATION\",\"startDate\":\"2027-04-01\","
                        + "\"endDate\":\"2027-04-01\",\"allDay\":true}",
                "{\"employeeId\":EMPLOYEE_ID,\"type\":\"other\","
                        + "\"endDate\":\"2027-04-01\",\"allDay\":true}",
                "{\"employeeId\":EMPLOYEE_ID,\"type\":\"other\",\"startDate\":null,"
                        + "\"endDate\":\"2027-04-01\",\"allDay\":true}",
                "{\"employeeId\":EMPLOYEE_ID,\"type\":\"other\",\"startDate\":\"2027-4-01\","
                        + "\"endDate\":\"2027-04-01\",\"allDay\":true}",
                "{\"employeeId\":EMPLOYEE_ID,\"type\":\"other\",\"startDate\":\"2027-02-30\","
                        + "\"endDate\":\"2027-04-01\",\"allDay\":true}",
                "{\"employeeId\":EMPLOYEE_ID,\"type\":\"other\",\"startDate\":\"2027-04-01T00:00:00\","
                        + "\"endDate\":\"2027-04-01\",\"allDay\":true}",
                "{\"employeeId\":EMPLOYEE_ID,\"type\":\"other\",\"startDate\":\"2027-04-01\","
                        + "\"allDay\":true}",
                "{\"employeeId\":EMPLOYEE_ID,\"type\":\"other\",\"startDate\":\"2027-04-01\","
                        + "\"endDate\":null,\"allDay\":true}",
                "{\"employeeId\":EMPLOYEE_ID,\"type\":\"other\",\"startDate\":\"2027-04-02\","
                        + "\"endDate\":\"2027-04-01\",\"allDay\":true}",
                "{\"employeeId\":EMPLOYEE_ID,\"type\":\"other\",\"startDate\":\"2027-04-01\","
                        + "\"endDate\":\"2027-04-01\"}",
                "{\"employeeId\":EMPLOYEE_ID,\"type\":\"other\",\"startDate\":\"2027-04-01\","
                        + "\"endDate\":\"2027-04-01\",\"allDay\":null}",
                "{\"employeeId\":EMPLOYEE_ID,\"type\":\"other\",\"startDate\":\"2027-04-01\","
                        + "\"endDate\":\"2027-04-01\",\"allDay\":\"true\"}",
                "{\"employeeId\":EMPLOYEE_ID,\"type\":\"other\",\"startDate\":\"2027-04-01\","
                        + "\"endDate\":\"2027-04-01\",\"allDay\":true,\"note\":\"  "
                        + "x".repeat(1001) + "  \"}",
                "{\"employeeId\":EMPLOYEE_ID,\"type\":\"other\",\"startDate\":\"2027-04-01\","
                        + "\"endDate\":\"2027-04-01\",\"allDay\":true,\"note\":42}");
    }

    @Test
    void shouldReturnNotFoundForUnknownEventAndEmployeeIds() {
        long employeeId = createEmployee("Unknown", "Employee");
        long eventId = createEvent(employeeId, "2027-04-01", "2027-04-01");
        String body = """
                {"employeeId":%d,"type":"other","startDate":"2027-04-01",
                "endDate":"2027-04-01","allDay":true}
                """.formatted(employeeId);
        String unknownEmployeeBody = body.replace(":" + employeeId, ":" + Long.MAX_VALUE);

        given()
                .when().get("/api/employee-events/{id}", Long.MAX_VALUE)
                .then().statusCode(404);
        given()
                .contentType(ContentType.JSON).body(body)
                .when().put("/api/employee-events/{id}", Long.MAX_VALUE)
                .then().statusCode(404);
        given()
                .when().delete("/api/employee-events/{id}", Long.MAX_VALUE)
                .then().statusCode(404);
        given()
                .contentType(ContentType.JSON)
                .body(unknownEmployeeBody)
                .when().post("/api/employee-events")
                .then().statusCode(404);
        given()
                .contentType(ContentType.JSON)
                .body(unknownEmployeeBody)
                .when().put("/api/employee-events/{id}", eventId)
                .then().statusCode(404);
        given()
                .when().get("/api/employee-events/{id}", eventId)
                .then().statusCode(200)
                .body("employeeId", equalTo((int) employeeId));
    }

    private static long createEvent(long employeeId, String startDate, String endDate) {
        return given()
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "employeeId", employeeId,
                        "type", "vacation",
                        "startDate", startDate,
                        "endDate", endDate,
                        "allDay", true))
                .when().post("/api/employee-events")
                .then()
                .statusCode(201)
                .extract().jsonPath().getLong("id");
    }

    private static long createEmployee(String firstName, String lastName) {
        return given()
                .contentType(ContentType.JSON)
                .body(Map.of("firstName", firstName, "lastName", lastName))
                .when().post("/api/employees")
                .then()
                .statusCode(201)
                .extract().jsonPath().getLong("id");
    }
}
