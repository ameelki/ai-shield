package io.aishield.monitor;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = { "spring.datasource.url=jdbc:h2:mem:${random.uuid}", "monitor.apps[0].name=boutique",
		"monitor.apps[0].key=cle-de-test-boutique", "monitor.apps[1].name=banque",
		"monitor.apps[1].key=cle-de-test-banque-1", "ai-shield.rate-limit.enabled=false" })
@AutoConfigureMockMvc
class MonitorTests {

	@Autowired
	private MockMvc mvc;

	private static MockHttpServletRequestBuilder send(String path, String key, String body) {
		return post("/api/ingest/" + path).header("X-Shield-Key", key).contentType(MediaType.APPLICATION_JSON).content(body);
	}

	private static String events(String id, String control, String decision, int count) {
		return """
				{"events":[{"id":"%s","timestamp":"%s","control":"%s","rule":"r","tool":"annuler","decision":"%s","count":%d}]}"""
			.formatted(id, Instant.now(), control, decision, count);
	}

	@Test
	void ingestionRequiresAValidKeyAndDashboardRequiresLogin() throws Exception {
		String body = events(UUID.randomUUID().toString(), "TOOL_GUARD", "BLOCKED", 1);
		this.mvc.perform(send("events", "mauvaise-cle-123456", body)).andExpect(status().isUnauthorized());
		this.mvc.perform(get("/api/overview")).andExpect(status().is3xxRedirection());
		this.mvc.perform(get("/api/overview").header("X-Shield-Key", "cle-de-test-boutique")).andExpect(status().is3xxRedirection());
	}

	@Test
	@WithMockUser
	void storesEventsOnceUnderTheAppOfTheKeyAndRaisesAlerts() throws Exception {
		String body = events(UUID.randomUUID().toString(), "TOOL_GUARD", "BLOCKED", 25);
		this.mvc.perform(send("events", "cle-de-test-boutique", body)).andExpect(status().isAccepted());
		this.mvc.perform(send("events", "cle-de-test-boutique", body)).andExpect(status().isAccepted());
		this.mvc.perform(send("heartbeat", "cle-de-test-boutique", """
				{"bootVersion":"4.2.1","mode":"BLOCK","uptimeSeconds":5,"heapUsedMb":50,"heapMaxMb":512,"requests":100,
				"errors":10,"totalMillis":900,"droppedEvents":0,"findings":["Actuator heapdump est exposé"]}"""))
			.andExpect(status().isAccepted());
		this.mvc.perform(get("/api/overview").param("app", "boutique"))
			.andExpect(jsonPath("$.blocked").value(25))
			.andExpect(jsonPath("$.apps[0].online").value(true))
			.andExpect(jsonPath("$.apps[0].averageMillis").value(9))
			.andExpect(jsonPath("$.alerts", hasSize(3)))
			.andExpect(jsonPath("$.alerts[*].message", hasItem("25 blocages en 5 minutes : attaque possible")));
		this.mvc.perform(get("/api/events").param("app", "boutique").param("control", "TOOL_GUARD"))
			.andExpect(jsonPath("$", hasSize(1)))
			.andExpect(jsonPath("$[0].tool").value("annuler"));
		this.mvc.perform(get("/api/events").param("app", "banque")).andExpect(jsonPath("$", hasSize(0)));
	}

	@Test
	void rejectsInvalidEvents() throws Exception {
		this.mvc.perform(send("events", "cle-de-test-boutique", events("x", "TOOL_GUARD", "BLOCKED", 1))).andExpect(status().isBadRequest());
		this.mvc.perform(send("events", "cle-de-test-boutique", events(UUID.randomUUID().toString(), "AUTRE", "BLOCKED", 1))).andExpect(status().isBadRequest());
	}

}
