package com.pluzenergia.visits.platform;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

/**
 * Pluz Energía feasibility visits platform.
 * Bounded contexts: iam, workforce, scheduling, routing, communications and analytics.
 */
@SpringBootApplication
@EnableJpaAuditing
public class PluzVisitsPlatformApplication {
    public static void main(String[] args) {
        SpringApplication.run(PluzVisitsPlatformApplication.class, args);
    }
}
