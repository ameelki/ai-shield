package io.aishield.monitor;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
class Dashboard {

	private static final int BUCKETS = 30;

	record Bucket(Instant start, int blocked, int masked, int observed) {
	}

	record Overview(int blocked, int masked, int observed, int allowedTools, List<Bucket> buckets, int bucketSeconds,
			List<AppHealth.AppView> apps, List<AppHealth.Alert> alerts) {
	}

	private final MonitorStore store;

	private final AppHealth health;

	Dashboard(MonitorStore store, AppHealth health) {
		this.store = store;
		this.health = health;
	}

	@GetMapping("/overview")
	Overview overview(@RequestParam(defaultValue = "60") int minutes, @RequestParam(defaultValue = "") String app) {
		Duration window = window(minutes);
		long step = window.toSeconds() / BUCKETS;
		long first = Instant.now().getEpochSecond() - window.toSeconds();
		int[][] counts = new int[BUCKETS][4];
		int[] totals = new int[4];
		for (MonitorStore.CountRow row : this.store.counts(window, app)) {
			int column = switch (row.decision()) {
				case "BLOCKED" -> 0;
				case "MASKED" -> 1;
				case "OBSERVED" -> 2;
				default -> 3;
			};
			int index = (int) Math.clamp((row.ts().toEpochSecond() - first) / step, 0, BUCKETS - 1);
			counts[index][column] += row.occurrences();
			totals[column] += row.occurrences();
		}
		List<Bucket> buckets = new ArrayList<>();
		for (int i = 0; i < BUCKETS; i++) {
			buckets.add(new Bucket(Instant.ofEpochSecond(first + i * step), counts[i][0], counts[i][1], counts[i][2]));
		}
		AppHealth.Snapshot health = this.health.snapshot();
		return new Overview(totals[0], totals[1], totals[2], totals[3], buckets, (int) step, health.apps(),
				health.alerts());
	}

	@GetMapping("/events")
	List<MonitorStore.EventRow> events(@RequestParam(defaultValue = "60") int minutes,
			@RequestParam(defaultValue = "") String app, @RequestParam(defaultValue = "") String control,
			@RequestParam(defaultValue = "") String decision, @RequestParam(defaultValue = "100") int limit) {
		return this.store.events(window(minutes), app, control, decision, Math.clamp(limit, 1, 500));
	}

	private static Duration window(int minutes) {
		return Duration.ofMinutes(Math.clamp(minutes, 5, 60 * 24 * 30));
	}

}
