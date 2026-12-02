package com.pluzenergia.visits.platform.shared.infrastructure.time;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

/** Exposes a business clock (America/Lima) so time-dependent rules can be tested. */
@Configuration
public class TimeConfiguration {
    @Bean
    public Clock clock(@Value("${app.time-zone:America/Lima}") String zone) {
        return Clock.system(ZoneId.of(zone));
    }
}
