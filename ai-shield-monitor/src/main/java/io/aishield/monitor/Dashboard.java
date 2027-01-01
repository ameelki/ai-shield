package io.aishield.monitor;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
class Dashboard {

	private static final int BUCKETS = 30;

	private static final Duration TRAFFIC_WINDOW = Duration.ofMinutes(5);

	record Bucket(Instant start, int blocked, int masked, int observed) {
	}

	record AppView(String name, boolean online, OffsetDateTime lastSeen, String bootVersion, String mode,
			long uptimeSeconds, long heapUsedMb, long heapMaxMb, long requests, double errorPercent, long averageMillis) {
	}

	record Alert(String level, String app, String message) {
	}

	record Overview(int blocked, int masked, int observed, int allowedTools, List<Bucket> buckets, int bucketSeconds,
			List<AppView> apps, List<Alert> alerts) {
	}

	private final MonitorStore store;

	private final MonitorProperties properties;

	Dashboard(MonitorStore store, MonitorProperties properties) {
		this.store = store;
		this.properties = properties;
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
		List<Alert> alerts = new ArrayList<>();
		List<AppView> apps = apps(alerts);
		return new Overview(totals[0], totals[1], totals[2], totals[3], buckets, (int) step, apps, alerts);
	}

	@GetMapping("/events")
	List<MonitorStore.EventRow> events(@RequestParam(defaultValue = "60") int minutes,
			@RequestParam(defaultValue = "") String app, @RequestParam(defaultValue = "") String control,
			@RequestParam(defaultValue = "") String decision, @RequestParam(defaultValue = "100") int limit) {
		return this.store.events(window(minutes), app, control, decision, Math.clamp(limit, 1, 500));
	}

	private List<AppView> apps(List<Alert> alerts) {
		Map<String, MonitorStore.TrafficRow> traffic = this.store.traffic(TRAFFIC_WINDOW)
			.stream()
			.collect(Collectors.toMap(MonitorStore.TrafficRow::app, Function.identity()));
		List<AppView> apps = new ArrayList<>();
		for (MonitorStore.StateRow s : this.store.states()) {
			MonitorStore.TrafficRow t = traffic.getOrDefault(s.app(), new MonitorStore.TrafficRow(s.app(), 0, 0, 0));
			boolean online = s.lastSeen().toInstant().isAfter(Instant.now().minusSeconds(this.properties.offlineAfterSeconds()));
			double errorPercent = (t.requests() > 0) ? 100.0 * t.errors() / t.requests() : 0;
			apps.add(new AppView(s.app(), online, s.lastSeen(), s.bootVersion(), s.shieldMode(), s.uptimeSeconds(),
					s.heapUsedMb(), s.heapMaxMb(), t.requests(), errorPercent,
					(t.requests() > 0) ? t.totalMillis() / t.requests() : 0));
			if (!online) {
				alerts.add(new Alert("critical", s.app(), "Application hors ligne : plus aucun signal reçu"));
			}
			long blocked = this.store.blocked(s.app(), TRAFFIC_WINDOW);
			if (blocked >= this.properties.blockedAlertThreshold()) {
				alerts.add(new Alert("critical", s.app(), blocked + " blocages en 5 minutes : attaque possible"));
			}
			if (t.requests() >= 20 && errorPercent >= this.properties.errorRateAlertPercent()) {
				alerts.add(new Alert("warning", s.app(), Math.round(errorPercent) + " % d'erreurs serveur en 5 minutes"));
			}
			if (s.droppedEvents() > 0) {
				alerts.add(new Alert("warning", s.app(), s.droppedEvents() + " événements perdus : journal central incomplet"));
			}
			s.findings().lines().filter((f) -> !f.isBlank()).forEach((f) -> alerts.add(new Alert("warning", s.app(), f)));
		}
		return apps;
	}

	private static Duration window(int minutes) {
		return Duration.ofMinutes(Math.clamp(minutes, 5, 60 * 24 * 30));
	}

}
