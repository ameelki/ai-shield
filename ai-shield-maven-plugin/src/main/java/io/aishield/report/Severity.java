package io.aishield.report;

public enum Severity {

	LOW("Faible"), MEDIUM("Moyenne"), HIGH("Haute");

	final String label;

	Severity(String label) {
		this.label = label;
	}

}
