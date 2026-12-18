package com.farmacia.scheduler.service;

import com.farmacia.scheduler.api.dto.AssignmentResponse;
import com.farmacia.scheduler.api.dto.EmployeeSummaryResponse;
import com.farmacia.scheduler.api.dto.WeekResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Generates a real week through the service with Sara on her seeded 30h period (V15) and checks
 * that the engine respects it end to end: target reported, hours within it, no anchor shifts.
 * Week 10 of 2027 (Mon 8 Mar): no holidays, Sara's maternity ended in 2026. Decision 036.
 */
@SpringBootTest
class ScheduleServiceReducedHoursTest {

    @DynamicPropertySource
    static void isolatedSqlite(DynamicPropertyRegistry registry) throws IOException {
        Path tempDir = Files.createTempDirectory("pharmacy-test-reduced-");
        String url = "jdbc:sqlite:" + tempDir.resolve("test.db").toAbsolutePath();
        registry.add("spring.datasource.url", () -> url);
        registry.add("spring.datasource.hikari.maximum-pool-size", () -> "1");
    }

    @Autowired ScheduleService scheduleService;

    private static final long SARA = 6;

    @Test
    void generate_respectsSaras30hPeriod() {
        WeekResponse week = scheduleService.generate(2027, 10);

        EmployeeSummaryResponse sara = week.employeeSummaries().stream()
                .filter(s -> s.employee().id() == SARA).findFirst().orElseThrow();
        assertThat(sara.targetHours()).isEqualTo(30);
        assertThat(sara.weeklyHours()).isBetween(27.0, 30.0);
        assertThat(sara.status()).isEqualTo("OK");

        // Everyone else stays on 40h.
        assertThat(week.employeeSummaries())
                .filteredOn(s -> s.employee().id() != SARA)
                .allSatisfy(s -> {
                    assertThat(s.targetHours()).isEqualTo(40);
                    assertThat(s.weeklyHours()).isLessThanOrEqualTo(40.0);
                });

        // Her weekday shifts are short and never the 08:00 opening or 22:00 closing.
        List<AssignmentResponse> saraWeekday = week.days().stream()
                .filter(d -> d.dayType().equals("WEEKDAY"))
                .flatMap(d -> d.assignments().stream())
                .filter(a -> a.employee().id() == SARA)
                .toList();
        assertThat(saraWeekday).isNotEmpty().allSatisfy(a -> {
            assertThat(a.hours()).isLessThanOrEqualTo(6.0);
            assertThat(a.startTime()).isNotEqualTo("08:00");
            assertThat(a.endTime()).isNotEqualTo("22:00");
        });

        // No pharmacist-coverage or over-target errors.
        assertThat(week.validationMessages())
                .noneMatch(m -> m.severity().equals("ERROR"));
    }
}
