package io.aishield;

public class ToolRefusedException extends RuntimeException {

	private final String rule;

	public ToolRefusedException(String tool, String rule) {
		super("Outil refusé : " + tool + " (" + rule + ")");
		this.rule = rule;
	}

	public String getRule() {
		return this.rule;
	}

}
