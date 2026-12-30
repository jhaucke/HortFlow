package com.github.jhaucke;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Alternative;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;

@QuarkusTest
@TestProfile(MonthlyWorkingTimeTargetTimeZoneTest.TimeZoneProfile.class)
class MonthlyWorkingTimeTargetTimeZoneTest {

    private static final Instant MONTH_BOUNDARY = Instant.parse("2026-12-31T23:30:00Z");
    private static final YearMonth JVM_MONTH = YearMonth.from(
            MONTH_BOUNDARY.atZone(ZoneId.systemDefault()));
    private static final ZoneId CONFIGURED_ZONE = JVM_MONTH.equals(YearMonth.of(2027, 1))
            ? ZoneId.of("Etc/GMT+12")
            : ZoneId.of("Pacific/Kiritimati");
    private static final String EXPECTED_MONTH = YearMonth.from(
            MONTH_BOUNDARY.atZone(CONFIGURED_ZONE)).toString();

    public static class TimeZoneProfile implements QuarkusTestProfile {

        @Override
        public Map<String, String> getConfigOverrides() {
            return Map.of(
                    "quarkus.arc.selected-alternatives", FixedInstantClock.class.getName(),
                    "hortflow.time-zone", CONFIGURED_ZONE.getId());
        }
    }

    @ApplicationScoped
    public static class FixedInstantClock extends ClockProducer {

        @Produces
        @Singleton
        @Alternative
        @Override
        Clock clock() {
            Clock configuredClock = super.clock();
            return new Clock() {
                @Override
                public ZoneId getZone() {
                    return configuredClock.getZone();
                }

                @Override
                public Clock withZone(ZoneId zone) {
                    return Clock.fixed(MONTH_BOUNDARY, zone);
                }

                @Override
                public Instant instant() {
                    return MONTH_BOUNDARY;
                }
            };
        }
    }

    @Test
    void shouldUseConfiguredServerTimeZoneForCurrentMonth() {
        given()
                .when().get("/api/monthly-working-time-targets")
                .then()
                .statusCode(200)
                .body("month", equalTo(EXPECTED_MONTH))
                .body("editable", equalTo(true));
    }
}
