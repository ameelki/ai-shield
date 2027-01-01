package io.aishield;

import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("ai-shield")
public class AiShieldProperties {

	public enum Mode { OBSERVE, BLOCK }

	public enum Policy { DENY, ALLOW }

	/** Active ou désactive toute la protection. */
	private boolean enabled = true;

	/** OBSERVE signale sans bloquer ; BLOCK applique les décisions. */
	private Mode mode = Mode.OBSERVE;

	/** Secret des empreintes du journal. Sans valeur, un secret aléatoire est créé à chaque démarrage. */
	private String hashSecret;

	private final RateLimit rateLimit = new RateLimit();

	private final Input input = new Input();

	private final Output output = new Output();

	private final Tools tools = new Tools();

	private final Monitor monitor = new Monitor();

	public boolean isEnabled() { return this.enabled; }
	public void setEnabled(boolean enabled) { this.enabled = enabled; }
	public Mode getMode() { return this.mode; }
	public void setMode(Mode mode) { this.mode = mode; }
	public String getHashSecret() { return this.hashSecret; }
	public void setHashSecret(String hashSecret) { this.hashSecret = hashSecret; }
	public RateLimit getRateLimit() { return this.rateLimit; }
	public Input getInput() { return this.input; }
	public Output getOutput() { return this.output; }
	public Tools getTools() { return this.tools; }
	public Monitor getMonitor() { return this.monitor; }

	public static class RateLimit {

		private boolean enabled = true;
		/** Requêtes par minute pour un compte connecté. */
		private int requestsPerMinute = 60;
		/** Requêtes par minute pour une adresse IP, avant la connexion. */
		private int ipRequestsPerMinute = 300;

		public boolean isEnabled() { return this.enabled; }
		public void setEnabled(boolean enabled) { this.enabled = enabled; }
		public int getRequestsPerMinute() { return this.requestsPerMinute; }
		public void setRequestsPerMinute(int value) { this.requestsPerMinute = value; }
		public int getIpRequestsPerMinute() { return this.ipRequestsPerMinute; }
		public void setIpRequestsPerMinute(int value) { this.ipRequestsPerMinute = value; }

	}

	public static class Input {

		private boolean enabled = true;
		private boolean maskPersonalData = true;
		/** Longueur maximale d'un message, en caractères. */
		private int maxLength = 8000;
		/** Jetons estimés (4 caractères par jeton) autorisés par utilisateur et par jour. */
		private long tokensPerDay = 50_000;
		/** Expressions régulières supplémentaires, appliquées au texte normalisé (minuscules, sans accents). */
		private List<String> extraPatterns = new ArrayList<>();

		public boolean isEnabled() { return this.enabled; }
		public void setEnabled(boolean enabled) { this.enabled = enabled; }
		public boolean isMaskPersonalData() { return this.maskPersonalData; }
		public void setMaskPersonalData(boolean value) { this.maskPersonalData = value; }
		public int getMaxLength() { return this.maxLength; }
		public void setMaxLength(int maxLength) { this.maxLength = maxLength; }
		public long getTokensPerDay() { return this.tokensPerDay; }
		public void setTokensPerDay(long tokensPerDay) { this.tokensPerDay = tokensPerDay; }
		public List<String> getExtraPatterns() { return this.extraPatterns; }
		public void setExtraPatterns(List<String> extraPatterns) { this.extraPatterns = extraPatterns; }

	}

	public static class Output {

		private boolean enabled = true;
		private boolean maskPersonalData = true;

		public boolean isEnabled() { return this.enabled; }
		public void setEnabled(boolean enabled) { this.enabled = enabled; }
		public boolean isMaskPersonalData() { return this.maskPersonalData; }
		public void setMaskPersonalData(boolean value) { this.maskPersonalData = value; }

	}

	public static class Tools {

		private boolean enabled = true;
		private Policy defaultPolicy = Policy.DENY;
		private List<Rule> allowed = new ArrayList<>();

		public boolean isEnabled() { return this.enabled; }
		public void setEnabled(boolean enabled) { this.enabled = enabled; }
		public Policy getDefaultPolicy() { return this.defaultPolicy; }
		public void setDefaultPolicy(Policy defaultPolicy) { this.defaultPolicy = defaultPolicy; }
		public List<Rule> getAllowed() { return this.allowed; }
		public void setAllowed(List<Rule> allowed) { this.allowed = allowed; }

		public static class Rule {

			private String name;
			/** Rôles autorisés. Une liste vide autorise tout appelant. */
			private Set<String> roles = new LinkedHashSet<>();
			private boolean humanApproval;

			public String getName() { return this.name; }
			public void setName(String name) { this.name = name; }
			public Set<String> getRoles() { return this.roles; }
			public void setRoles(Set<String> roles) { this.roles = roles; }
			public boolean isHumanApproval() { return this.humanApproval; }
			public void setHumanApproval(boolean humanApproval) { this.humanApproval = humanApproval; }

		}

	}

	public static class Monitor {

		/** Adresse de l'application de monitoring. Vide = journal local uniquement. */
		private URI url;
		/** Clé d'ingestion de cette application. */
		private String key;

		public URI getUrl() { return this.url; }
		public void setUrl(URI url) { this.url = url; }
		public String getKey() { return this.key; }
		public void setKey(String key) { this.key = key; }

	}

}
