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
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Holidays can be closed days (decision 043); Christmas is seeded and generated as closed. */
@SpringBootTest
@AutoConfigureMockMvc
class HolidayControllerTest {

    @DynamicPropertySource
    static void isolatedSqlite(DynamicPropertyRegistry registry) throws IOException {
        Path tempDir = Files.createTempDirectory("pharmacy-test-holidays-");
        String url = "jdbc:sqlite:" + tempDir.resolve("test.db").toAbsolutePath();
        registry.add("spring.datasource.url", () -> url);
        registry.add("spring.datasource.hikari.maximum-pool-size", () -> "1");
    }

    @Autowired MockMvc mockMvc;

    @Test
    void christmasIsClosed_seededAndGenerated_otherHolidaysOpen() throws Exception {
        for (int year : new int[] { 2026, 2031 }) {   // 2026 seeded by V3 + V17, 2031 generated on demand
            String body = mockMvc.perform(get("/api/holidays?year=" + year))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            List<Boolean> christmas = JsonPath.read(body, "$[?(@.date == '" + year + "-12-25')].closed");
            List<Boolean> newYear = JsonPath.read(body, "$[?(@.date == '" + year + "-01-01')].closed");
            assertThat(christmas).as("Natal %d", year).containsExactly(true);
            assertThat(newYear).as("Ano Novo %d", year).containsExactly(false);
        }
    }

    @Test
    void aHolidayCanBeSwitchedBetweenOpenAndClosed() throws Exception {
        String created = mockMvc.perform(post("/api/holidays").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"date": "2032-06-13", "name": "Teste", "closed": false}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.closed").value(false))
                .andReturn().getResponse().getContentAsString();
        Integer id = JsonPath.read(created, "$.id");

        mockMvc.perform(put("/api/holidays/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"date": "2032-06-13", "name": "Teste", "closed": true}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.closed").value(true));

        // Leaving "closed" out of an update keeps it as it was.
        mockMvc.perform(put("/api/holidays/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"date": "2032-06-13", "name": "Teste renomeado"}
                                """))
                .andExpect(jsonPath("$.closed").value(true))
                .andExpect(jsonPath("$.name").value("Teste renomeado"));
    }
}
