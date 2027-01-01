package io.aishield.monitor;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = { "spring.datasource.url=jdbc:h2:mem:${random.uuid}", "monitor.apps[0].name=boutique",
		"monitor.apps[0].key=cle-de-test-boutique", "monitor.mcp-token=" + ClaudeConnectorTests.TOKEN,
		"ai-shield.rate-limit.enabled=false" })
@AutoConfigureMockMvc
class ClaudeConnectorTests {

	static final String TOKEN = "jeton-de-test-0123456789-0123456789";

	@Autowired
	private MockMvc mvc;

	private static MockHttpServletRequestBuilder rpc(String method, String params) {
		return post("/mcp").contentType(MediaType.APPLICATION_JSON)
			.accept(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM)
			.content("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"%s\",\"params\":%s}".formatted(method, params));
	}

	private ResultActions call(String tool, String arguments) throws Exception {
		return this.mvc.perform(rpc("tools/call", "{\"name\":\"%s\",\"arguments\":%s}".formatted(tool, arguments))
			.header("Authorization", "Bearer " + TOKEN)).andExpect(status().isOk());
	}

	@Test
	void requiresItsOwnTokenWhichOpensNothingElse() throws Exception {
		this.mvc.perform(rpc("tools/list", "{}")).andExpect(status().isUnauthorized());
		this.mvc.perform(rpc("tools/list", "{}").header("Authorization", "Bearer faux")).andExpect(status().isUnauthorized());
		this.mvc.perform(rpc("tools/list", "{}").header("X-Shield-Key", "cle-de-test-boutique")).andExpect(status().isUnauthorized());
		this.mvc.perform(get("/api/overview").header("Authorization", "Bearer " + TOKEN)).andExpect(status().is3xxRedirection());
		this.mvc.perform(post("/api/ingest/events").header("Authorization", "Bearer " + TOKEN)
			.contentType(MediaType.APPLICATION_JSON).content("{\"events\":[]}")).andExpect(status().isUnauthorized());
	}

	@Test
	void offersOnlyReadOnlyTools() throws Exception {
		this.mvc.perform(rpc("tools/list", "{}").header("Authorization", "Bearer " + TOKEN))
			.andExpect(jsonPath("$.result.tools[*].name",
					containsInAnyOrder("etat_securite", "principales_attaques", "evenements")))
			.andExpect(jsonPath("$.result.tools[*].annotations.readOnlyHint", everyItem(is(true))));
	}

	@Test
	void readsEventsAndRejectsAnUnknownApplication() throws Exception {
		this.mvc.perform(post("/api/ingest/heartbeat").header("X-Shield-Key", "cle-de-test-boutique")
			.contentType(MediaType.APPLICATION_JSON).content("""
				{"bootVersion":"4.2.1","mode":"BLOCK","uptimeSeconds":5,"heapUsedMb":50,"heapMaxMb":512,"requests":1,
				"errors":0,"totalMillis":9,"droppedEvents":0,"findings":[]}""")).andExpect(status().isAccepted());
		for (int count : new int[] { 25, 2 }) {
			this.mvc.perform(post("/api/ingest/events").header("X-Shield-Key", "cle-de-test-boutique")
				.contentType(MediaType.APPLICATION_JSON).content("""
					{"events":[{"id":"%s","timestamp":"%s","control":"TOOL_GUARD","rule":"role","tool":"annuler","decision":"BLOCKED","count":%d}]}"""
					.formatted(UUID.randomUUID(), Instant.now(), count))).andExpect(status().isAccepted());
		}
		call("etat_securite", "{}").andExpect(jsonPath("$.result.content[0].text", containsString("\"blocked\":27")))
			.andExpect(jsonPath("$.result.content[0].text", containsString("attaque possible")));
		call("principales_attaques", "{\"application\":\"boutique\"}")
			.andExpect(jsonPath("$.result.content[0].text", containsString("\"occurrences\":27")));
		call("evenements", "{\"decision\":\"BLOCKED\",\"limite\":1}")
			.andExpect(jsonPath("$.result.content[0].text", containsString("\"truncated\":true")))
			.andExpect(jsonPath("$.result.content[0].text", containsString("\"ts\":\"20")));
		call("evenements", "{\"decision\":\"MASKED\"}")
			.andExpect(jsonPath("$.result.content[0].text", containsString("\"events\":[]")));
		call("etat_securite", "{\"application\":\"boutiqe\"}").andExpect(jsonPath("$.result.isError").value(true))
			.andExpect(jsonPath("$.result.content[0].text", containsString("Applications connues : [boutique]")));
	}

}
