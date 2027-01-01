package io.aishield.monitor;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
class MonitorStore {

	record EventRow(String app, OffsetDateTime ts, String requestId, String userRef, String control, String ruleName,
			String tool, String decision, int occurrences) {
	}

	record CountRow(OffsetDateTime ts, String decision, int occurrences) {
	}

	record RuleRow(String app, String control, String ruleName, String tool, String decision, long occurrences,
			OffsetDateTime lastSeen) {
	}

	record StateRow(String app, OffsetDateTime lastSeen, String bootVersion, String shieldMode, long uptimeSeconds,
			long heapUsedMb, long heapMaxMb, long droppedEvents, String findings) {
	}

	record TrafficRow(String app, long requests, long errors, long totalMillis) {
	}

	record AlertMailRow(OffsetDateTime lastSent, OffsetDateTime lastSeen) {
	}

	private final JdbcClient jdbc;

	private final MonitorProperties properties;

	MonitorStore(JdbcClient jdbc, MonitorProperties properties) {
		this.jdbc = jdbc;
		this.properties = properties;
	}

	/** Un envoi répété après une coupure ne crée pas de doublon : l'identifiant est unique. */
	@Transactional
	void saveEvents(String app, List<Ingest.Event> events) {
		Instant now = Instant.now();
		for (Ingest.Event e : events) {
			Instant ts = e.timestamp().isAfter(now) ? now : e.timestamp();
			this.jdbc.sql("""
					insert into event(id, app, ts, request_id, user_ref, control, rule_name, tool, decision, prompt_hash, occurrences)
					select ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ? where not exists (select 1 from event where id = ?)""")
				.params(e.id(), app, utc(ts), e.requestId(), e.user(), e.control().name(), e.rule(), e.tool(),
						e.decision().name(), e.promptHash(), e.count(), e.id())
				.update();
		}
	}

	@Transactional
	void saveHeartbeat(String app, Ingest.Heartbeat h) {
		OffsetDateTime now = utc(Instant.now());
		this.jdbc.sql("insert into heartbeat(app, ts, requests, errors, total_millis) values (?, ?, ?, ?, ?)")
			.params(app, now, h.requests(), h.errors(), h.totalMillis())
			.update();
		this.jdbc.sql("merge into app_state key(app) values (?, ?, ?, ?, ?, ?, ?, ?, ?)")
			.params(app, now, h.bootVersion(), h.mode(), h.uptimeSeconds(), h.heapUsedMb(), h.heapMaxMb(),
					h.droppedEvents(), String.join("\n", h.findings()))
			.update();
	}

	List<StateRow> states() {
		return this.jdbc.sql("select * from app_state order by app").query(StateRow.class).list();
	}

	List<TrafficRow> traffic(Duration window) {
		return this.jdbc.sql("""
				select app, sum(requests) requests, sum(errors) errors, sum(total_millis) total_millis
				from heartbeat where ts > ? group by app""")
			.param(since(window))
			.query(TrafficRow.class)
			.list();
	}

	List<CountRow> counts(Duration window, String app) {
		return this.jdbc.sql("""
				select ts, decision, occurrences from event
				where ts > :since and (:app = '' or app = :app)""")
			.param("since", since(window))
			.param("app", app)
			.query(CountRow.class)
			.list();
	}

	List<EventRow> events(Duration window, String app, String control, String decision, int limit) {
		return this.jdbc.sql("""
				select app, ts, request_id, user_ref, control, rule_name, tool, decision, occurrences from event
				where ts > :since and (:app = '' or app = :app) and (:control = '' or control = :control)
				and (:decision = '' or decision = :decision) order by ts desc limit :limit""")
			.param("since", since(window))
			.param("app", app)
			.param("control", control)
			.param("decision", decision)
			.param("limit", limit)
			.query(EventRow.class)
			.list();
	}

	List<RuleRow> topRules(Duration window, String app, int limit) {
		return this.jdbc.sql("""
				select app, control, rule_name, tool, decision, sum(occurrences) occurrences, max(ts) last_seen from event
				where ts > :since and (:app = '' or app = :app) and decision <> 'ALLOWED'
				group by app, control, rule_name, tool, decision order by occurrences desc, last_seen desc limit :limit""")
			.param("since", since(window))
			.param("app", app)
			.param("limit", limit)
			.query(RuleRow.class)
			.list();
	}

	long blocked(String app, Duration window) {
		return this.jdbc.sql("select coalesce(sum(occurrences), 0) from event where app = ? and decision = 'BLOCKED' and ts > ?")
			.params(app, since(window))
			.query(Long.class)
			.single();
	}

	Optional<AlertMailRow> alertMail(String app, String code) {
		return this.jdbc.sql("select last_sent, last_seen from alert_mail where app = ? and code = ?")
			.params(app, code)
			.query(AlertMailRow.class)
			.optional();
	}

	void saveAlertMail(String app, String code, Instant lastSent, Instant lastSeen) {
		this.jdbc.sql("merge into alert_mail key(app, code) values (?, ?, ?, ?)")
			.params(app, code, utc(lastSent), utc(lastSeen))
			.update();
	}

	@Scheduled(fixedDelayString = "PT1H")
	void purge() {
		this.jdbc.sql("delete from event where ts < ?").param(since(Duration.ofDays(this.properties.eventRetentionDays()))).update();
		this.jdbc.sql("delete from heartbeat where ts < ?").param(since(Duration.ofDays(7))).update();
	}

	private static OffsetDateTime since(Duration window) {
		return utc(Instant.now().minus(window));
	}

	private static OffsetDateTime utc(Instant instant) {
		return instant.atOffset(ZoneOffset.UTC);
	}

}
