package com.github.jhaucke;

import io.quarkus.test.junit.QuarkusIntegrationTest;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

@QuarkusIntegrationTest
class MonthlyWorkingTimeTargetResourceIT extends MonthlyWorkingTimeTargetResourceTest {

    @Override
    @Test
    @Disabled("The packaged application uses its own server-local clock")
    void shouldRetainHistoricalTargetAndProtectEmployeeAfterMonthChanges() {
        super.shouldRetainHistoricalTargetAndProtectEmployeeAfterMonthChanges();
    }
}
