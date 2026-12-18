package com.incidents;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
class IncidentReportingApplicationTests {

    @Test
    void contextLoads() {
        // Verifies the Spring context, Flyway migrations and JPA mappings start cleanly
    }
}
