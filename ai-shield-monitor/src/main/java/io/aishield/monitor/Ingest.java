package io.aishield.monitor;

import java.security.Principal;
import java.time.Instant;
import java.util.List;

import io.aishield.Control;
import io.aishield.Decision;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/ingest")
class Ingest {

	record Event(@NotNull @Pattern(regexp = "[0-9a-fA-F-]{36}") String id, @NotNull Instant timestamp,
			@Size(max = 40) String requestId, @Size(max = 40) String user, @NotNull Control control,
			@Size(max = 120) String rule, @Size(max = 120) String tool, @NotNull Decision decision,
			@Size(max = 100) String promptHash, @Min(1) @Max(1_000_000) int count) {
	}

	record Batch(@NotNull @Size(max = 200) List<@Valid @NotNull Event> events) {
	}

	record Heartbeat(@Size(max = 30) String bootVersion, @Size(max = 20) String mode,
			@PositiveOrZero long uptimeSeconds, @PositiveOrZero long heapUsedMb, @PositiveOrZero long heapMaxMb,
			@PositiveOrZero long requests, @PositiveOrZero long errors, @PositiveOrZero long totalMillis,
			@PositiveOrZero long droppedEvents, @NotNull @Size(max = 20) List<@NotNull @Size(max = 190) String> findings) {
	}

	private final MonitorStore store;

	Ingest(MonitorStore store) {
		this.store = store;
	}

	/** Le nom de l'application vient de sa clé, jamais du contenu envoyé. */
	@PostMapping("/events")
	@ResponseStatus(HttpStatus.ACCEPTED)
	void events(@Valid @RequestBody Batch batch, Principal app) {
		this.store.saveEvents(app.getName(), batch.events());
	}

	@PostMapping("/heartbeat")
	@ResponseStatus(HttpStatus.ACCEPTED)
	void heartbeat(@Valid @RequestBody Heartbeat heartbeat, Principal app) {
		this.store.saveHeartbeat(app.getName(), heartbeat);
	}

}
