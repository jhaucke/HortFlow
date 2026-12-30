package com.github.jhaucke;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Alternative;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.concurrent.atomic.AtomicReference;

@ApplicationScoped
public class TestClock {

    private static final AtomicReference<Clock> DELEGATE = new AtomicReference<>(
            Clock.systemDefaultZone());

    @Produces
    @Singleton
    @Alternative
    Clock clock() {
        return new Clock() {
            @Override
            public ZoneId getZone() {
                return DELEGATE.get().getZone();
            }

            @Override
            public Clock withZone(ZoneId zone) {
                return DELEGATE.get().withZone(zone);
            }

            @Override
            public Instant instant() {
                return DELEGATE.get().instant();
            }
        };
    }

    public static void advanceMonths(int months) {
        Clock current = DELEGATE.get();
        DELEGATE.set(Clock.fixed(
                current.instant().atZone(current.getZone()).plusMonths(months).toInstant(),
                current.getZone()));
    }

    public static void reset() {
        DELEGATE.set(Clock.systemDefaultZone());
    }
}
