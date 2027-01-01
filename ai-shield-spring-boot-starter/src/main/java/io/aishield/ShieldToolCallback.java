package io.aishield;

import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.metadata.ToolMetadata;

/** Enveloppe un outil Spring AI : droits avant l'appel, contrôle du résultat après. */
public class ShieldToolCallback implements ToolCallback {

	private final ToolCallback delegate;

	private final AiShield shield;

	public ShieldToolCallback(ToolCallback delegate, AiShield shield) {
		this.delegate = delegate;
		this.shield = shield;
	}

	@Override
	public ToolDefinition getToolDefinition() {
		return this.delegate.getToolDefinition();
	}

	@Override
	public ToolMetadata getToolMetadata() {
		return this.delegate.getToolMetadata();
	}

	@Override
	public String call(String input) {
		return call(input, null);
	}

	@Override
	public String call(String input, ToolContext context) {
		String name = getToolDefinition().name();
		try {
			this.shield.checkTool(name, input);
		}
		catch (ToolRefusedException ex) {
			return "Action refusée par la politique de sécurité (" + ex.getRule() + ").";
		}
		String result = (context != null) ? this.delegate.call(input, context) : this.delegate.call(input);
		AiShield.Verdict verdict = this.shield.inspectUntrusted(name, result);
		return verdict.blocked() ? "Résultat retiré : contenu suspect." : verdict.text();
	}

}
