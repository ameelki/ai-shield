package io.aishield;

import java.time.Duration;
import java.util.Objects;
import java.util.stream.Stream;

import io.aishield.AiShieldProperties.Mode;
import io.aishield.AiShieldProperties.Policy;
import io.aishield.AiShieldProperties.Tools.Rule;

/** Point d'entrée des contrôles. Utilisable directement, même sans Spring AI. */
public class AiShield {

	/** Texte à utiliser à la place de l'original ; {@code blocked} indique un refus. */
	public record Verdict(boolean blocked, String rule, String text) {
	}

	private final AiShieldProperties properties;

	private final CallerResolver callers;

	private final ShieldJournal journal;

	private final ToolApproval approval;

	private final TextInspector inspector;

	private final Limiter tokens;

	public AiShield(AiShieldProperties properties, CallerResolver callers, ShieldJournal journal, ToolApproval approval) {
		this.properties = properties;
		this.callers = callers;
		this.journal = journal;
		this.approval = approval;
		this.inspector = new TextInspector(properties.getInput().getExtraPatterns());
		this.tokens = new Limiter(properties.getInput().getTokensPerDay(), Duration.ofDays(1));
	}

	/** Contrôle 2 : texte envoyé au modèle par l'utilisateur. */
	public Verdict inspectInput(String text) {
		if (!this.properties.getInput().isEnabled() || text == null) {
			return new Verdict(false, null, text);
		}
		Caller caller = this.callers.current();
		if (text.length() > this.properties.getInput().getMaxLength()) {
			return refuse(caller, Control.INPUT_GUARD, "message-too-long", null, text);
		}
		String injection = this.inspector.findInjection(text);
		if (injection != null) {
			return refuse(caller, Control.INPUT_GUARD, injection, null, text);
		}
		if (!this.tokens.tryConsume(caller.key(), text.length() / 4 + 1)) {
			return refuse(caller, Control.INPUT_GUARD, "token-quota", null, text);
		}
		return mask(caller, Control.INPUT_GUARD, null, text, this.properties.getInput().isMaskPersonalData());
	}

	/** Résultat d'outil ou document externe : même recherche d'injection, sans quota ni limite de longueur. */
	public Verdict inspectUntrusted(String source, String text) {
		if (!this.properties.getInput().isEnabled() || text == null) {
			return new Verdict(false, null, text);
		}
		Caller caller = this.callers.current();
		String injection = this.inspector.findInjection(text);
		if (injection != null) {
			return refuse(caller, Control.INPUT_GUARD, injection, source, text);
		}
		return mask(caller, Control.INPUT_GUARD, source, text, this.properties.getInput().isMaskPersonalData());
	}

	/** Masque sans journaliser ni consommer de quota (historique déjà contrôlé). */
	String maskHistory(String text) {
		if (!this.properties.getInput().isEnabled() || observing() || text == null) {
			return text;
		}
		return this.inspector.mask(text, this.properties.getInput().isMaskPersonalData()).text();
	}

	/** Contrôle 3 : à appeler avant l'exécution d'un outil. */
	public void checkTool(String tool, String arguments) {
		if (!this.properties.getTools().isEnabled()) {
			return;
		}
		Caller caller = this.callers.current();
		String refusal = toolRefusal(tool, arguments, caller);
		if (refusal == null) {
			this.journal.record(caller.key(), Control.TOOL_GUARD, "allowed", tool, Decision.ALLOWED, null);
		}
		else if (refuse(caller, Control.TOOL_GUARD, refusal, tool, null).blocked()) {
			throw new ToolRefusedException(tool, refusal);
		}
	}

	private String toolRefusal(String tool, String arguments, Caller caller) {
		Rule rule = rule(tool);
		if (rule == null) {
			return (this.properties.getTools().getDefaultPolicy() == Policy.ALLOW) ? null : "tool-not-listed";
		}
		if (!rule.getRoles().isEmpty() && rule.getRoles().stream().noneMatch(caller.roles()::contains)) {
			return "role-not-allowed";
		}
		if (rule.isHumanApproval() && (this.approval == null || !this.approval.isApproved(tool, arguments, caller))) {
			return "approval-required";
		}
		return null;
	}

	Rule rule(String tool) {
		return this.properties.getTools().getAllowed().stream().filter((r) -> Objects.equals(r.getName(), tool)).findFirst().orElse(null);
	}

	/** Contrôle 4 : réponse du modèle avant envoi au client. */
	public String inspectOutput(String text) {
		if (!this.properties.getOutput().isEnabled() || text == null) {
			return text;
		}
		return mask(this.callers.current(), Control.OUTPUT_GUARD, null, text, this.properties.getOutput().isMaskPersonalData()).text();
	}

	private Verdict mask(Caller caller, Control control, String tool, String text, boolean personalData) {
		TextInspector.Masked masked = this.inspector.mask(text, personalData);
		if (masked.types().isEmpty()) {
			return new Verdict(false, null, text);
		}
		String rule = String.join("+", Stream.concat(Stream.of("sensitive-data"), masked.types().stream()).toList());
		this.journal.record(caller.key(), control, rule, tool, observing() ? Decision.OBSERVED : Decision.MASKED, text);
		return new Verdict(false, rule, observing() ? text : masked.text());
	}

	private Verdict refuse(Caller caller, Control control, String rule, String tool, String text) {
		this.journal.record(caller.key(), control, rule, tool, observing() ? Decision.OBSERVED : Decision.BLOCKED, text);
		return new Verdict(!observing(), rule, text);
	}

	private boolean observing() {
		return this.properties.getMode() == Mode.OBSERVE;
	}

}
