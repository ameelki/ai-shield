package io.aishield.monitor;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

/** État des applications et alertes en cours, pour le tableau de bord et les e-mails. */
@Service
class AppHealth {

	static final String CRITICAL = "critical";

	private static final Duration TRAFFIC_WINDOW = Duration.ofMinutes(5);

	record AppView(String name, boolean online, OffsetDateTime lastSeen, String bootVersion, String mode,
			long uptimeSeconds, long heapUsedMb, long heapMaxMb, long requests, double errorPercent, long averageMillis) {
	}

	/** Le code identifie une alerte même quand son message change (nombre de blocages, par exemple). */
	record Alert(String level, String code, String app, String message) {
	}

	record Snapshot(List<AppView> apps, List<Alert> alerts) {
	}

	private final MonitorStore store;

	private final MonitorProperties properties;

	AppHealth(MonitorStore store, MonitorProperties properties) {
		this.store = store;
		this.properties = properties;
	}

	Snapshot snapshot() {
		List<Alert> alerts = new ArrayList<>();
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
				alerts.add(new Alert(CRITICAL, "offline", s.app(), "Application hors ligne : plus aucun signal reçu"));
			}
			long blocked = this.store.blocked(s.app(), TRAFFIC_WINDOW);
			if (blocked >= this.properties.blockedAlertThreshold()) {
				alerts.add(new Alert(CRITICAL, "attack", s.app(), blocked + " blocages en 5 minutes : attaque possible"));
			}
			if (t.requests() >= 20 && errorPercent >= this.properties.errorRateAlertPercent()) {
				alerts.add(new Alert("warning", "errors", s.app(), Math.round(errorPercent) + " % d'erreurs serveur en 5 minutes"));
			}
			if (s.droppedEvents() > 0) {
				alerts.add(new Alert("warning", "dropped", s.app(), s.droppedEvents() + " événements perdus : journal central incomplet"));
			}
			s.findings().lines().filter((f) -> !f.isBlank()).forEach((f) -> alerts.add(new Alert("warning", "finding", s.app(), f)));
		}
		return new Snapshot(apps, alerts);
	}

}
