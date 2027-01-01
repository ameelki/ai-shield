package io.aishield;

import org.springframework.ai.tool.ToolCallback;

/** Protège des outils Spring AI. Un outil non passé ici n'est pas contrôlé. */
public class ShieldTools {

	private final AiShield shield;

	private final StartupCheck check;

	ShieldTools(AiShield shield, StartupCheck check) {
		this.shield = shield;
		this.check = check;
	}

	public ToolCallback[] protect(ToolCallback... tools) {
		ToolCallback[] result = new ToolCallback[tools.length];
		for (int i = 0; i < tools.length; i++) {
			String name = tools[i].getToolDefinition().name();
			if (this.shield.rule(name) == null) {
				this.check.add("Outil d'IA sans règle d'accès : " + name);
			}
			result[i] = new ShieldToolCallback(tools[i], this.shield);
		}
		return result;
	}

}
