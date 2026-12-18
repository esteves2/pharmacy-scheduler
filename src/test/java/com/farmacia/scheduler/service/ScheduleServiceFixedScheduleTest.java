package com.farmacia.scheduler.service;

import com.farmacia.scheduler.api.dto.AssignmentResponse;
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
 * Jéssica's seeded fixed schedule (V16, 10-18 Monday to Friday from 4 Jan 2027) reaches the
 * engine through the service. Week 10 of 2027 (Mon 8 Mar) has no holidays. Decision 040.
 */
@SpringBootTest
class ScheduleServiceFixedScheduleTest {

    @DynamicPropertySource
    static void isolatedSqlite(DynamicPropertyRegistry registry) throws IOException {
        Path tempDir = Files.createTempDirectory("pharmacy-test-fixed-");
        String url = "jdbc:sqlite:" + tempDir.resolve("test.db").toAbsolutePath();
        registry.add("spring.datasource.url", () -> url);
        registry.add("spring.datasource.hikari.maximum-pool-size", () -> "1");
    }

    @Autowired ScheduleService scheduleService;

    private static final long JESSICA = 3;

    @Test
    void generate_keepsJessicaOnTenToEighteen_weekdaysOnly() {
        WeekResponse week = scheduleService.generate(2027, 10);

        List<AssignmentResponse> weekday = week.days().stream()
                .filter(d -> d.dayType().equals("WEEKDAY"))
                .flatMap(d -> d.assignments().stream())
                .filter(a -> a.employee().id() == JESSICA)
                .toList();
        assertThat(weekday).hasSize(5).allSatisfy(a -> {
            assertThat(a.startTime()).isEqualTo("10:00");
            assertThat(a.endTime()).isEqualTo("18:00");
        });
        assertThat(week.days().stream()
                .filter(d -> !d.dayType().equals("WEEKDAY"))
                .flatMap(d -> d.assignments().stream()))
                .noneMatch(a -> a.employee().id() == JESSICA);
        assertThat(week.validationMessages()).noneMatch(m -> m.severity().equals("ERROR"));
    }
}
