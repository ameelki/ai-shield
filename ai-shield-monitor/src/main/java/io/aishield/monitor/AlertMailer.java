package io.aishield.monitor;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;

/** Envoie les alertes critiques par e-mail : un message par alerte, puis un rappel par heure au plus. */
@Component
class AlertMailer {

	private static final Logger log = LoggerFactory.getLogger(AlertMailer.class);

	private static final Duration REMINDER = Duration.ofHours(1);

	/** Une alerte absente moins longtemps que cela est la même : évite un e-mail à chaque oscillation autour du seuil. */
	private static final Duration SAME_ALERT = Duration.ofMinutes(5);

	private final AppHealth health;

	private final MonitorStore store;

	private final JavaMailSender sender;

	private final List<String> to;

	private final String from;

	private final Set<String> declaredApps;

	AlertMailer(AppHealth health, MonitorStore store, MonitorProperties properties, ObjectProvider<JavaMailSender> sender,
			@Value("${spring.mail.username:}") String account) {
		this.health = health;
		this.store = store;
		this.sender = sender.getIfAvailable();
		this.to = properties.mail().to();
		this.from = StringUtils.hasText(properties.mail().from()) ? properties.mail().from() : account;
		this.declaredApps = properties.apps().stream().map(MonitorProperties.App::name).collect(Collectors.toSet());
		if (!this.to.isEmpty()) {
			Assert.state(this.sender != null, "monitor.mail.to est défini : indiquez aussi le serveur d'envoi (spring.mail.host)");
			Assert.state(StringUtils.hasText(this.from), "monitor.mail.to est défini : indiquez l'expéditeur (monitor.mail.from)");
			log.info("Alertes par e-mail activées");
		}
	}

	/** Le délai initial laisse aux applications le temps de se signaler après un redémarrage du monitoring. */
	@Scheduled(initialDelayString = "PT1M", fixedDelayString = "PT15S")
	void check() {
		check(Instant.now());
	}

	void check(Instant now) {
		if (this.to.isEmpty()) {
			return;
		}
		for (AppHealth.Alert alert : this.health.snapshot().alerts()) {
			if (AppHealth.CRITICAL.equals(alert.level()) && this.declaredApps.contains(alert.app())) {
				handle(alert, now);
			}
		}
	}

	private void handle(AppHealth.Alert alert, Instant now) {
		Optional<MonitorStore.AlertMailRow> known = this.store.alertMail(alert.app(), alert.code())
			.filter((row) -> row.lastSeen().toInstant().isAfter(now.minus(SAME_ALERT)));
		Instant lastSent = known.map((row) -> row.lastSent().toInstant()).orElse(null);
		if (lastSent == null || !lastSent.isAfter(now.minus(REMINDER))) {
			if (send(alert, lastSent != null)) {
				lastSent = now;
			}
		}
		// Après un échec d'envoi, une nouvelle alerte n'est pas enregistrée : elle sera retentée au prochain passage.
		if (lastSent != null) {
			this.store.saveAlertMail(alert.app(), alert.code(), lastSent, now);
		}
	}

	private boolean send(AppHealth.Alert alert, boolean reminder) {
		SimpleMailMessage mail = new SimpleMailMessage();
		mail.setFrom(this.from);
		mail.setTo(this.to.toArray(String[]::new));
		mail.setSubject("[AI Shield] " + (reminder ? "Rappel, alerte" : "Alerte") + " critique : " + alert.app());
		mail.setText("""
				Application : %s
				Alerte : %s

				Ouvrez le tableau de bord AI Shield pour voir le détail.
				Si l'alerte continue, un rappel est envoyé au plus toutes les heures.
				""".formatted(alert.app(), alert.message()));
		try {
			this.sender.send(mail);
			return true;
		}
		catch (MailException ex) {
			log.warn("E-mail d'alerte non envoyé pour {} ({}) : {}", alert.app(), alert.code(), ex.getMessage());
			return false;
		}
	}

}
