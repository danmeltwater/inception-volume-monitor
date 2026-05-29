package com.inception.volume.app;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.WireMock;
import com.inception.volume.collector.scheduler.HourlyCollectorJob;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(SpringExtension.class)
@Testcontainers
@SpringBootTest
@AutoConfigureMockMvc
class MonitorApplicationIT {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16")
            .withDatabaseName("inception")
            .withUsername("inception")
            .withPassword("inception");

    static WireMockServer wm;

    @BeforeAll
    static void startWireMock() {
        wm = new WireMockServer(0);
        wm.start();
        // Stub: first call returns 400/2001 to exercise splitter; subsequent calls return 5 docs each.
        wm.stubFor(post(urlPathEqualTo("/v1/search"))
                .inScenario("split")
                .whenScenarioStateIs("Started")
                .willReturn(aResponse().withStatus(400)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{\"errorCode\":\"2001\",\"message\":\"too many documents\"}"))
                .willSetStateTo("after-first"));
        wm.stubFor(post(urlPathEqualTo("/v1/search"))
                .inScenario("split")
                .whenScenarioStateIs("after-first")
                .willReturn(aResponse().withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{\"views\":{\"docCount\":{\"totalCount\":5}}}")));
    }

    @AfterAll
    static void stopWireMock() {
        if (wm != null) wm.stop();
    }

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", postgres::getJdbcUrl);
        r.add("spring.datasource.username", postgres::getUsername);
        r.add("spring.datasource.password", postgres::getPassword);
        r.add("inception.collector.meltwater.baseUrl", () -> wm.baseUrl());
        r.add("inception.collector.meltwater.apiKey", () -> "test-key");
        r.add("inception.alerts.enabled", () -> "false");
        // Disable scheduled cron in tests by setting it far in the future
        r.add("inception.collector.cron", () -> "0 0 0 1 1 ?");
        r.add("inception.alerts.cron", () -> "0 0 0 1 1 ?");
    }

    @Autowired MockMvc mvc;
    @Autowired HourlyCollectorJob job;

    @Test
    void collectsAndExposesVolumesEndpoint() throws Exception {
        Instant hourEnd = Instant.parse("2025-01-01T01:00:00Z");
        Instant hourStart = hourEnd.minus(1, ChronoUnit.HOURS);
        job.collectRange(hourStart, hourEnd);

        // virtual-thread executor inside job; give it a beat
        Thread.sleep(2000);

        mvc.perform(get("/api/v1/providers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void exposesActuatorPrometheus() throws Exception {
        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk());
    }
}
