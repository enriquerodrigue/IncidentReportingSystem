package com.incidents.demo;

import javax.sql.DataSource;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Loads demo users and reports (db/demo/demo-data.sql) for local development.
 *
 * Runs at startup when app.demo-data.enabled is true (DEMO_DATA env var). It loads once,
 * next to whatever is already in the database: if the demo accounts exist it does nothing.
 * To load it fresh, empty the database (e.g. docker compose down -v) and restart.
 * Regenerate the SQL with scripts/generate_demo_data.py.
 */
@Component
@ConditionalOnProperty(name = "app.demo-data.enabled", havingValue = "true")
public class DemoDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);
    private static final String SCRIPT = "db/demo/demo-data.sql";
    /** First account the script creates; if it exists, the demo data is already loaded. */
    private static final String MARKER_USERNAME = "dana.whitfield";

    private final DataSource dataSource;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;

    public DemoDataSeeder(DataSource dataSource, JdbcTemplate jdbc, PlatformTransactionManager txManager) {
        this.dataSource = dataSource;
        this.jdbc = jdbc;
        this.tx = new TransactionTemplate(txManager);
    }

    @Override
    public void run(ApplicationArguments args) {
        Long existing = jdbc.queryForObject(
                "SELECT COUNT(*) FROM users WHERE username = ?", Long.class, MARKER_USERNAME);
        if (existing != null && existing > 0) {
            log.info("Demo data already loaded, skipping");
            return;
        }
        try {
            // All or nothing, on one connection (the script uses session variables)
            tx.executeWithoutResult(status ->
                    new ResourceDatabasePopulator(new ClassPathResource(SCRIPT)).execute(dataSource));
            log.info("Demo data loaded: {} users, {} reports",
                    jdbc.queryForObject("SELECT COUNT(*) FROM users", Long.class),
                    jdbc.queryForObject("SELECT COUNT(*) FROM incidents", Long.class));
        } catch (RuntimeException e) {
            // Don't stop the app over demo data; nothing was saved
            log.warn("Demo data could not be loaded and was rolled back: {}", e.getMessage());
        }
    }
}
