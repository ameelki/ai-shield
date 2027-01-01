package io.aishield;

import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.RemovalCause;
import com.github.benmanes.caffeine.cache.Scheduler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.json.JsonMapper;

/** Journal de sécurité commun : une ligne JSON par décision, puis envoi aux abonnés (monitoring). */
public class ShieldJournal {

	private static final Logger log = LoggerFactory.getLogger("ai-shield.security");

	private final JsonMapper json = JsonMapper.builder().build();

	private final SecretKeySpec key;

	private final List<Consumer<ShieldEvent>> listeners = new CopyOnWriteArrayList<>();

	private record Burst(String userKey, Control control, String rule, Decision decision, AtomicInteger count) {
	}

	/** Refus en rafale : le premier est écrit aussitôt, les suivants sont regroupés sur 10 s. */
	private final Cache<String, Burst> bursts = Caffeine.newBuilder()
		.maximumSize(10_000)
		.expireAfterWrite(Duration.ofSeconds(10))
		.scheduler(Scheduler.systemScheduler())
		.executor(Runnable::run)
		.removalListener((String key, Burst burst, RemovalCause cause) -> writeRest(burst))
		.build();

	public ShieldJournal(String secret) {
		byte[] bytes = new byte[32];
		if (secret == null || secret.isBlank()) {
			new SecureRandom().nextBytes(bytes);
		}
		else {
			bytes = secret.getBytes(StandardCharsets.UTF_8);
		}
		this.key = new SecretKeySpec(bytes, "HmacSHA256");
	}

	public void addListener(Consumer<ShieldEvent> listener) {
		this.listeners.add(listener);
	}

	void record(String userKey, Control control, String rule, String tool, Decision decision, String text) {
		write(userKey, control, rule, tool, decision, text, 1);
	}

	void recordRepeated(String userKey, Control control, String rule, Decision decision) {
		Burst burst = this.bursts.get(userKey + "|" + rule + "|" + decision,
				(k) -> new Burst(userKey, control, rule, decision, new AtomicInteger()));
		if (burst.count().incrementAndGet() == 1) {
			write(userKey, control, rule, null, decision, null, 1);
		}
	}

	private void writeRest(Burst burst) {
		int rest = burst.count().get() - 1;
		if (rest > 0) {
			write(burst.userKey(), burst.control(), burst.rule(), null, burst.decision(), null, rest);
		}
	}

	/** Écrit les regroupements en attente, notamment à l'arrêt de l'application. */
	void flush() {
		this.bursts.invalidateAll();
	}

	private void write(String userKey, Control control, String rule, String tool, Decision decision, String text, int count) {
		ShieldEvent event = new ShieldEvent(UUID.randomUUID().toString(), Instant.now(), RequestIds.current(),
				pseudonym(userKey), control, rule, tool, decision, (text != null) ? "hmac-sha256:" + hmac(text) : null, count);
		log.info(this.json.writeValueAsString(event));
		this.listeners.forEach((listener) -> listener.accept(event));
	}

	String pseudonym(String userKey) {
		return "u-" + hmac(userKey).substring(0, 12);
	}

	private String hmac(String text) {
		try {
			Mac mac = Mac.getInstance("HmacSHA256");
			mac.init(this.key);
			return HexFormat.of().formatHex(mac.doFinal(text.getBytes(StandardCharsets.UTF_8)));
		}
		catch (NoSuchAlgorithmException | InvalidKeyException ex) {
			throw new IllegalStateException(ex);
		}
	}

}
