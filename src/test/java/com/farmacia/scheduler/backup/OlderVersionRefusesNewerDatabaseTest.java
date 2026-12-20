package com.farmacia.scheduler.backup;

import com.farmacia.scheduler.PharmacySchedulerApplication;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * An older .msi installed over a newer one must not start on the newer database (decision 046):
 * {@code spring.flyway.ignore-migration-patterns} is empty, so Flyway's validation fails on a
 * migration the code doesn't know instead of ignoring it.
 */
class OlderVersionRefusesNewerDatabaseTest {

    @TempDir Path dir;

    private ConfigurableApplicationContext start(String url) {
        // Command-line arguments, not builder defaults: defaults rank below application.properties,
        // which would point the datasource back at ${app.db.path}.
        return new SpringApplicationBuilder(PharmacySchedulerApplication.class)
                .run("--spring.datasource.url=" + url,
                        "--spring.datasource.hikari.maximum-pool-size=1",
                        "--spring.main.web-application-type=none");
    }

    @Test
    void startup_failsWhenTheDatabaseHasAMigrationThisVersionDoesNotKnow() throws Exception {
        String url = "jdbc:sqlite:" + dir.resolve("pharmacy.db").toAbsolutePath();
        try (ConfigurableApplicationContext ignored = start(url)) {
            // first start: every bundled migration applies, as on a fresh install
        }
        try (Connection c = DriverManager.getConnection(url); Statement s = c.createStatement()) {
            s.execute("""
                    INSERT INTO flyway_schema_history
                      (installed_rank, version, description, type, script, checksum,
                       installed_by, installed_on, execution_time, success)
                    VALUES ((SELECT MAX(installed_rank) + 1 FROM flyway_schema_history), '999',
                            'from a newer version', 'SQL', 'V999__from_a_newer_version.sql', 0,
                            'test', CURRENT_TIMESTAMP, 0, 1)
                    """);
        }

        assertThatThrownBy(() -> start(url).close())
                .rootCause()
                .hasMessageContaining("999");
    }
}
