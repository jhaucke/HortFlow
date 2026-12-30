package com.github.jhaucke;

import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.Clock;
import java.time.ZoneId;
import java.util.Optional;

public class ClockProducer {

    @ConfigProperty(name = "hortflow.time-zone")
    Optional<String> configuredTimeZone;

    @Produces
    @Singleton
    Clock clock() {
        ZoneId zone = configuredTimeZone
                .filter(timeZone -> !timeZone.isBlank())
                .map(ZoneId::of)
                .orElseGet(ZoneId::systemDefault);
        return Clock.system(zone);
    }
}
