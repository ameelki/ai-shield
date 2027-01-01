package io.aishield.monitor;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@SpringBootTest(properties = { "spring.datasource.url=jdbc:h2:mem:${random.uuid}", "monitor.apps[0].name=boutique",
		"monitor.apps[0].key=cle-de-test-boutique", "monitor.mail.to=equipe@exemple.test",
		"monitor.mail.from=monitoring@exemple.test" })
class AlertMailerTests {

	private static final Instant T0 = Instant.now();

	@Autowired
	private AlertMailer mailer;

	@Autowired
	private MonitorStore store;

	@Autowired
	private JdbcClient jdbc;

	@MockitoBean
	private JavaMailSender sender;

	@BeforeEach
	void clean() {
		for (String table : List.of("event", "heartbeat", "app_state", "alert_mail")) {
			this.jdbc.sql("delete from " + table).update();
		}
	}

	private void heartbeat(String app, String... findings) {
		this.store.saveHeartbeat(app, new Ingest.Heartbeat("4.2.1", "BLOCK", 5, 50, 512, 0, 0, 0, 0, List.of(findings)));
	}

	private void lastSeen(Duration ago) {
		this.jdbc.sql("update app_state set last_seen = ?").param(Instant.now().minus(ago).atOffset(ZoneOffset.UTC)).update();
	}

	private List<SimpleMailMessage> sent(int count) {
		ArgumentCaptor<SimpleMailMessage> mails = ArgumentCaptor.forClass(SimpleMailMessage.class);
		verify(this.sender, times(count)).send(mails.capture());
		return mails.getAllValues();
	}

	@Test
	void sendsOneMailThenAReminderEveryHour() {
		heartbeat("boutique");
		lastSeen(Duration.ofMinutes(10));
		for (int minute = 0; minute <= 61; minute++) {
			this.mailer.check(T0.plus(Duration.ofMinutes(minute)));
		}
		List<SimpleMailMessage> mails = sent(2);
		assertThat(mails.get(0).getTo()).containsExactly("equipe@exemple.test");
		assertThat(mails.get(0).getFrom()).isEqualTo("monitoring@exemple.test");
		assertThat(mails.get(0).getSubject()).isEqualTo("[AI Shield] Alerte critique : boutique");
		assertThat(mails.get(0).getText()).contains("Application hors ligne");
		assertThat(mails.get(1).getSubject()).contains("Rappel");
	}

	@Test
	void briefRecoveryIsTheSameAlertButALongOneIsNot() {
		heartbeat("boutique");
		lastSeen(Duration.ofMinutes(10));
		this.mailer.check(T0);
		heartbeat("boutique");
		this.mailer.check(T0.plusSeconds(60));
		lastSeen(Duration.ofMinutes(10));
		this.mailer.check(T0.plusSeconds(120));
		sent(1);
		this.mailer.check(T0.plusSeconds(120 + 360));
		assertThat(sent(2).get(1).getSubject()).doesNotContain("Rappel");
	}

	@Test
	void retriesAfterAFailedSend() {
		heartbeat("boutique");
		lastSeen(Duration.ofMinutes(10));
		doThrow(new MailSendException("serveur indisponible")).when(this.sender).send(any(SimpleMailMessage.class));
		this.mailer.check(T0);
		doNothing().when(this.sender).send(any(SimpleMailMessage.class));
		this.mailer.check(T0.plusSeconds(15));
		this.mailer.check(T0.plusSeconds(30));
		sent(2);
	}

	@Test
	void ignoresWarningsAndAppsNoLongerDeclared() {
		heartbeat("ancienne");
		lastSeen(Duration.ofMinutes(10));
		heartbeat("boutique", "Actuator heapdump est exposé");
		this.mailer.check(T0);
		sent(0);
	}

}
