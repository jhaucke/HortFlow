package com.github.jhaucke;

import io.quarkus.test.junit.QuarkusIntegrationTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import io.restassured.http.ContentType;
import org.h2.tools.Server;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.YearMonth;
import java.util.Map;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.junit.jupiter.api.Assertions.assertEquals;

@QuarkusIntegrationTest
@TestProfile(MonthlyWorkingTimeTargetHistoryIT.HistoryDatabaseProfile.class)
class MonthlyWorkingTimeTargetHistoryIT {

    private static final String DATABASE_NAME = "history-" + UUID.randomUUID();
    private static Server server;
    private static String jdbcUrl;

    public static class HistoryDatabaseProfile implements QuarkusTestProfile {

        public HistoryDatabaseProfile() {
            try {
                startDatabase();
            } catch (SQLException exception) {
                throw new IllegalStateException("Could not start historical test database", exception);
            }
        }

        @Override
        public Map<String, String> getConfigOverrides() {
            return Map.of("quarkus.datasource.jdbc.url", jdbcUrl);
        }
    }

    private static void startDatabase() throws SQLException {
        server = Server.createTcpServer("-tcpPort", "0", "-tcpAllowOthers", "-ifNotExists").start();
        jdbcUrl = "jdbc:h2:tcp://localhost:" + server.getPort() + "/mem:" + DATABASE_NAME
                + ";DB_CLOSE_DELAY=-1";
    }

    @AfterAll
    static void stopDatabase() {
        if (server != null) {
            server.stop();
        }
    }

    @Test
    void shouldRetainHistoricalTargetAndProtectEmployeeThroughPublicApi() throws SQLException {
        long id = createEmployee();
        String pastMonth = YearMonth.now().minusMonths(1).toString();
        insertHistoricalTarget(id, pastMonth, "20.00");

        given()
                .when().get("/api/monthly-working-time-targets?month={month}", pastMonth)
                .then()
                .statusCode(200)
                .body("editable", equalTo(false))
                .body("employees.find { it.id == " + id + " }.weeklyHours", equalTo(20.0f));
        putTarget(id, pastMonth, 40).statusCode(400);
        deleteTarget(id, pastMonth).statusCode(400);
        given()
                .when().delete("/api/employees/{id}", id)
                .then()
                .statusCode(409);

        given()
                .when().get("/api/monthly-working-time-targets?month={month}", pastMonth)
                .then()
                .statusCode(200)
                .body("employees.find { it.id == " + id + " }.weeklyHours", equalTo(20.0f));
    }

    private static long createEmployee() {
        return given()
                .contentType(ContentType.JSON)
                .body(Map.of("firstName", "Historical", "lastName", "Employee"))
                .when().post("/api/employees")
                .then()
                .statusCode(201)
                .extract().jsonPath().getLong("id");
    }

    // JDBC arranges an otherwise unreachable historical state; every behavior assertion uses HTTP.
    private static void insertHistoricalTarget(long employeeId, String month, String weeklyHours)
            throws SQLException {
        try (Connection connection = DriverManager.getConnection(jdbcUrl, "sa", "sa");
                PreparedStatement statement = connection.prepareStatement(
                        "insert into monthly_working_time_target"
                                + " (employee_id, target_month, weekly_hours) values (?, ?, ?)")) {
            statement.setLong(1, employeeId);
            statement.setString(2, month);
            statement.setBigDecimal(3, new java.math.BigDecimal(weeklyHours));
            assertEquals(1, statement.executeUpdate());
        }
    }

    private static io.restassured.response.ValidatableResponse putTarget(
            long id, String month, double weeklyHours) {
        return given()
                .contentType(ContentType.JSON)
                .body(Map.of("weeklyHours", weeklyHours))
                .when().put("/api/employees/{id}/monthly-working-time-targets/{month}", id, month)
                .then();
    }

    private static io.restassured.response.ValidatableResponse deleteTarget(long id, String month) {
        return given()
                .when().delete("/api/employees/{id}/monthly-working-time-targets/{month}", id, month)
                .then();
    }
}
