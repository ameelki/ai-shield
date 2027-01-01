package io.aishield.report;

import java.util.List;
import java.util.function.Function;

/** Une règle : ce qu'elle cherche, pourquoi, et comment corriger. */
record Rule(String id, String theme, String title, String why, String fix, Function<Project, Outcome> check) {

	static final String SECURITY = "Sécurité";

	static final String QUALITY = "Qualité";

	static final String SHIELD = "AI Shield";

	/** Résultat d'une règle. Sans sujet à contrôler, {@code skipped} dit pourquoi. */
	record Outcome(List<Finding> findings, String skipped) {

		static Outcome of(List<Finding> findings) {
			return new Outcome(List.copyOf(findings), null);
		}

		static Outcome notApplicable(String reason) {
			return new Outcome(List.of(), reason);
		}

	}

}
