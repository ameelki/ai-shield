package io.aishield;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.boot.SpringBootVersion;
import org.springframework.core.env.Environment;
import org.springframework.util.StringUtils;

/** Contrôle de configuration au démarrage. Signale sans empêcher le lancement. */
public class StartupCheck {

	private static final Logger log = LoggerFactory.getLogger(StartupCheck.class);

	private final List<String> findings = new CopyOnWriteArrayList<>();

	StartupCheck(Environment env, AiShieldProperties properties) {
		Set<String> include = StringUtils.commaDelimitedListToSet(
				env.getProperty("management.endpoints.web.exposure.include", "").replace(" ", ""));
		Set<String> exclude = StringUtils.commaDelimitedListToSet(
				env.getProperty("management.endpoints.web.exposure.exclude", "").replace(" ", ""));
		if (include.contains("*") && !exclude.contains("*")) {
			add("Actuator expose tous ses points d'accès (exposure.include=*)");
		}
		String access = env.getProperty("management.endpoint.heapdump.access", "none").toLowerCase(Locale.ROOT);
		if ((include.contains("*") || include.contains("heapdump")) && !exclude.contains("heapdump")
				&& !exclude.contains("*") && !access.equals("none")) {
			add("Actuator heapdump est exposé : il peut contenir des mots de passe et des clés");
		}
		String vulnerable = vulnerableBoot(SpringBootVersion.getVersion());
		if (vulnerable != null) {
			add(vulnerable);
		}
		if (properties.getTools().getDefaultPolicy() == AiShieldProperties.Policy.ALLOW) {
			add("Les outils d'IA sans règle sont autorisés (tools.default-policy=allow)");
		}
		if (properties.getMonitor().getUrl() != null && "http".equals(properties.getMonitor().getUrl().getScheme())
				&& !Set.of("localhost", "127.0.0.1", "[::1]").contains(properties.getMonitor().getUrl().getHost())) {
			add("Le monitoring est joint en HTTP non chiffré");
		}
	}

	/** Seuils issus de CVE-2026-59409 (spring.io) : corrigé en 4.0.10 et 4.1.3. */
	static String vulnerableBoot(String version) {
		String[] parts = version.split("[.-]");
		int major = Integer.parseInt(parts[0]);
		int minor = Integer.parseInt(parts[1]);
		int patch = parts[2].matches("\\d+") ? Integer.parseInt(parts[2]) : 0;
		boolean old = major < 4 || (major == 4 && minor == 0 && patch < 10) || (major == 4 && minor == 1 && patch < 3);
		return old ? "Spring Boot " + version + " est à mettre à jour (CVE-2026-59409)" : null;
	}

	public void add(String finding) {
		if (!this.findings.contains(finding)) {
			this.findings.add(finding);
			log.warn("AI Shield : {}", finding);
		}
	}

	public List<String> getFindings() {
		return List.copyOf(this.findings);
	}

}
