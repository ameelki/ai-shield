package io.aishield;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.beans.factory.DisposableBean;
import org.springframework.boot.SpringBootVersion;

/** Envoi asynchrone vers le monitoring. Une panne du monitoring ne ralentit jamais l'application. */
class MonitorClient implements DisposableBean {

	private static final Logger log = LoggerFactory.getLogger(MonitorClient.class);

	private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();

	private final JsonMapper json = JsonMapper.builder().build();

	private final BlockingQueue<ShieldEvent> queue = new ArrayBlockingQueue<>(5000);

	private final AtomicLong dropped = new AtomicLong();

	private final ScheduledExecutorService executor = Executors
		.newSingleThreadScheduledExecutor(Thread.ofPlatform().daemon().name("ai-shield-monitor").factory());

	private final AiShieldProperties properties;

	private final TrafficStats stats;

	private final StartupCheck check;

	private List<ShieldEvent> pending = List.of();

	private boolean reachable = true;

	MonitorClient(AiShieldProperties properties, ShieldJournal journal, TrafficStats stats, StartupCheck check) {
		this.properties = properties;
		this.stats = stats;
		this.check = check;
		journal.addListener((event) -> {
			if (!this.queue.offer(event)) {
				this.dropped.incrementAndGet();
			}
		});
		this.executor.scheduleWithFixedDelay(() -> safely(this::sendEvents), 1, 2, TimeUnit.SECONDS);
		this.executor.scheduleWithFixedDelay(() -> safely(this::sendHeartbeat), 1, 10, TimeUnit.SECONDS);
	}

	private void sendEvents() throws IOException, InterruptedException {
		do {
			if (this.pending.isEmpty()) {
				List<ShieldEvent> batch = new ArrayList<>();
				this.queue.drainTo(batch, 200);
				this.pending = batch;
			}
			if (this.pending.isEmpty()) {
				return;
			}
			post("/api/ingest/events", Map.of("events", this.pending));
			this.pending = List.of();
		}
		while (!this.queue.isEmpty());
	}

	private void sendHeartbeat() throws IOException, InterruptedException {
		Runtime runtime = Runtime.getRuntime();
		TrafficStats.Snapshot traffic = this.stats.drain();
		post("/api/ingest/heartbeat",
				Map.of("bootVersion", SpringBootVersion.getVersion(), "mode", this.properties.getMode().name(),
						"uptimeSeconds", ManagementFactory.getRuntimeMXBean().getUptime() / 1000, "heapUsedMb",
						(runtime.totalMemory() - runtime.freeMemory()) >> 20, "heapMaxMb", runtime.maxMemory() >> 20,
						"requests", traffic.requests(), "errors", traffic.errors(), "totalMillis",
						traffic.totalMillis(), "droppedEvents", this.dropped.get(), "findings",
						this.check.getFindings()));
	}

	private void post(String path, Object body) throws IOException, InterruptedException {
		URI url = URI.create(this.properties.getMonitor().getUrl().toString().replaceAll("/+$", "") + path);
		HttpRequest request = HttpRequest.newBuilder(url)
			.timeout(Duration.ofSeconds(5))
			.header("Content-Type", "application/json")
			.header("X-Shield-Key", String.valueOf(this.properties.getMonitor().getKey()))
			.POST(HttpRequest.BodyPublishers.ofString(this.json.writeValueAsString(body)))
			.build();
		int status = this.http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
		if (status != 202) {
			throw new IOException("réponse HTTP " + status);
		}
		if (!this.reachable) {
			log.info("AI Shield : monitoring de nouveau joignable");
			this.reachable = true;
		}
	}

	private interface Task {

		void run() throws IOException, InterruptedException;

	}

	private void safely(Task task) {
		try {
			task.run();
		}
		catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
		}
		catch (IOException | RuntimeException ex) {
			if (this.reachable) {
				log.warn("AI Shield : monitoring injoignable ({}), nouvel essai automatique", ex.toString());
				this.reachable = false;
			}
		}
	}

	@Override
	public void destroy() {
		this.executor.shutdownNow();
	}

}
