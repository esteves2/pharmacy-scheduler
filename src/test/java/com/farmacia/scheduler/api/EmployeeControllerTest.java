package com.farmacia.scheduler.api;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Vacation-balance adjustment (decision 035) and reduced working-hours periods (decision 036),
 * end to end through the HTTP layer on a fresh, fully migrated database.
 */
@SpringBootTest
@AutoConfigureMockMvc
class EmployeeControllerTest {

    @DynamicPropertySource
    static void isolatedSqlite(DynamicPropertyRegistry registry) throws IOException {
        Path tempDir = Files.createTempDirectory("pharmacy-test-employees-");
        String url = "jdbc:sqlite:" + tempDir.resolve("test.db").toAbsolutePath();
        registry.add("spring.datasource.url", () -> url);
        registry.add("spring.datasource.hikari.maximum-pool-size", () -> "1");
    }

    @Autowired MockMvc mockMvc;

    // ---------------------------------------------------------------- vacation balance

    @Test
    void holidaysRemaining_canBeSetManually_andLaterFeriasStillCountDown() throws Exception {
        long id = 5; // Cristina
        int before = remaining(id);

        // Manager sets the balance 3 days higher (e.g. days carried over).
        mockMvc.perform(put("/api/employees/" + id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(employeeBody("Cristina", before + 3)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.holidaysRemaining").value(before + 3));
        assertThat(remaining(id)).isEqualTo(before + 3);

        // Saving again without touching the balance keeps it (no drift).
        mockMvc.perform(put("/api/employees/" + id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(employeeBody("Cristina", before + 3)))
                .andExpect(status().isOk());
        assertThat(remaining(id)).isEqualTo(before + 3);

        // One more férias day this year is taken off the adjusted balance.
        String day = aWorkingDayThisYear().toString();
        mockMvc.perform(post("/api/absences")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"employeeId": %d, "startDate": "%s", "endDate": "%s", "type": "FERIAS", "note": null}
                                """.formatted(id, day, day)))
                .andExpect(status().isCreated());
        assertThat(remaining(id)).isEqualTo(before + 2);

        // Setting it back to the computed value removes the adjustment.
        mockMvc.perform(put("/api/employees/" + id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(employeeBody("Cristina", before - 1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.holidaysRemaining").value(before - 1));
    }

    @Test
    void feriasCountWorkingDaysOnly_aMondayToSundayWeekCostsFive() throws Exception {
        long id = 4; // Andreia
        int before = remaining(id);
        LocalDate monday = aWorkingDayThisYear().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        mockMvc.perform(post("/api/absences")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"employeeId": %d, "startDate": "%s", "endDate": "%s", "type": "FERIAS", "note": null}
                                """.formatted(id, monday, monday.plusDays(6))))
                .andExpect(status().isCreated());
        assertThat(remaining(id)).isEqualTo(before - 5);
    }

    @Test
    void trainingAbsence_doesNotCountAgainstVacation() throws Exception {
        long id = 7; // Natty
        int before = remaining(id);
        String day = aWorkingDayThisYear().plusDays(1).toString();
        mockMvc.perform(post("/api/absences")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"employeeId": %d, "startDate": "%s", "endDate": "%s", "type": "TRAINING", "note": "Formação"}
                                """.formatted(id, day, day)))
                .andExpect(status().isCreated());
        assertThat(remaining(id)).isEqualTo(before);
    }

    // ---------------------------------------------------------------- working hours

    @Test
    void workingHours_addListDelete_andValidation() throws Exception {
        long id = 2; // Nidia
        String base = "/api/employees/" + id + "/working-hours";

        String created = mockMvc.perform(post(base)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"startDate": "2030-01-01", "endDate": "2030-06-30", "weeklyHours": 30, "note": "Teste"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.weeklyHours").value(30))
                .andExpect(jsonPath("$.endDate").value("2030-06-30"))
                .andReturn().getResponse().getContentAsString();
        Integer periodId = JsonPath.read(created, "$.id");

        // Overlapping period for the same person is rejected.
        mockMvc.perform(post(base).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"startDate": "2030-03-01", "endDate": null, "weeklyHours": 20, "note": null}
                                """))
                .andExpect(status().isConflict());
        // Out-of-range hours and an end before the start are rejected.
        mockMvc.perform(post(base).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"startDate": "2031-01-01", "endDate": null, "weeklyHours": 50, "note": null}
                                """))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post(base).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"startDate": "2031-01-01", "endDate": null, "weeklyHours": 2, "note": null}
                                """))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post(base).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"startDate": "2031-05-01", "endDate": "2031-04-01", "weeklyHours": 30, "note": null}
                                """))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get(base))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        mockMvc.perform(delete(base + "/" + periodId))
                .andExpect(status().isNoContent());
        mockMvc.perform(get(base))
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void weeklyHours_reflectsTheActivePeriod() throws Exception {
        // Sara has a 30h period from 2026-10-05 to 2027-03-31 (V15, V18); everyone else is 40h.
        // weeklyHours reads today's date, so the expectation follows the period's end.
        int saraHours = java.time.LocalDate.now().isAfter(java.time.LocalDate.of(2027, 3, 31)) ? 40 : 30;
        mockMvc.perform(get("/api/employees/6"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.weeklyHours").value(saraHours));
        mockMvc.perform(get("/api/employees/1"))
                .andExpect(jsonPath("$.weeklyHours").value(40));
    }

    // ---------------------------------------------------------------- fixed schedule (decision 040)

    @Test
    void fixedSchedule_addListDelete_andValidation() throws Exception {
        long id = 1; // Paula
        String base = "/api/employees/" + id + "/fixed-schedule";

        String created = mockMvc.perform(post(base).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"startDate": "2030-01-01", "endDate": "2030-06-30", "startTime": "09:00", "endTime": "17:00", "note": "Teste"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.startTime").value("09:00"))
                .andExpect(jsonPath("$.endTime").value("17:00"))
                .andReturn().getResponse().getContentAsString();
        Integer periodId = JsonPath.read(created, "$.id");

        // Overlap with the same person's period.
        mockMvc.perform(post(base).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"startDate": "2030-06-01", "endDate": null, "startTime": "10:00", "endTime": "18:00", "note": null}
                                """))
                .andExpect(status().isConflict());
        // Before opening, longer than 8h, unparsable time, end date before start.
        for (String body : new String[] {
                """
                {"startDate": "2031-01-01", "endDate": null, "startTime": "07:00", "endTime": "15:00", "note": null}""",
                """
                {"startDate": "2031-01-01", "endDate": null, "startTime": "10:00", "endTime": "20:00", "note": null}""",
                """
                {"startDate": "2031-01-01", "endDate": null, "startTime": "dez", "endTime": "18:00", "note": null}""",
                """
                {"startDate": "2031-05-01", "endDate": "2031-04-01", "startTime": "10:00", "endTime": "18:00", "note": null}"""}) {
            mockMvc.perform(post(base).contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest());
        }

        mockMvc.perform(get(base)).andExpect(jsonPath("$.length()").value(1));
        mockMvc.perform(delete(base + "/" + periodId)).andExpect(status().isNoContent());
        mockMvc.perform(get(base)).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void jessica_hasTheSeededTenToEighteenFromJanuary2027() throws Exception {
        mockMvc.perform(get("/api/employees/3/fixed-schedule"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].startDate").value("2027-01-04"))
                .andExpect(jsonPath("$[0].startTime").value("10:00"))
                .andExpect(jsonPath("$[0].endTime").value("18:00"));
    }

    // ---------------------------------------------------------------- helpers

    /**
     * A Wednesday between 8 and 14 July this year. Its Mon–Sun week (6–19 July at the extremes)
     * never holds a public holiday: the nearest are 1 July (Dia da Região) and the Easter-derived
     * ones, which all fall before late June.
     */
    private static LocalDate aWorkingDayThisYear() {
        return LocalDate.of(LocalDate.now().getYear(), 7, 8).with(TemporalAdjusters.nextOrSame(DayOfWeek.WEDNESDAY));
    }

    private int remaining(long id) throws Exception {
        String json = mockMvc.perform(get("/api/employees/" + id))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        Integer value = JsonPath.read(json, "$.holidaysRemaining");
        return value;
    }

    private static String employeeBody(String name, int holidaysRemaining) {
        return """
                {"name": "%s", "role": "F", "phone": null, "email": null, "notes": null, "birthday": null,
                 "holidaysUsed": 0, "holidaysRemaining": %d, "weeklyHours": 40}
                """.formatted(name, holidaysRemaining);
    }
}
