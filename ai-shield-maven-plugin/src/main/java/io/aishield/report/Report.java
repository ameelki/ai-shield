package io.aishield.report;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;

/** Résultat complet d'un contrôle. C'est aussi le contenu du fichier JSON. */
public record Report(String project, String version, String createdAt, int classes, int sourceFiles, List<Result> results,
		List<String> unreadableFiles, List<String> notCovered) {

	public enum Status {

		PROBLEM("Problème"), TO_CHECK("À vérifier"), OK("Rien trouvé"), NOT_APPLICABLE("Sans objet"), IGNORED("Ignorée"),
		NOT_RUN("Non contrôlée");

		final String label;

		Status(String label) {
			this.label = label;
		}

	}

	public record Result(String id, String theme, String title, Status status, String why, String fix, String note,
			List<Finding> findings) {
	}

	/** Points des guides qu'aucune règle ne sait juger : ils sont affichés dans chaque rapport. */
	static final List<String> NOT_COVERED = List.of(
			"Le propriétaire des données : un utilisateur peut-il lire ou changer ce qui appartient à un autre ?",
			"Les documents, pages web et résultats d'outils donnés à l'IA : sont-ils traités comme des textes non fiables ?",
			"L'usage de la réponse de l'IA : est-elle contrôlée avant d'être affichée, enregistrée ou exécutée ?",
			"Les actions répétées : un paiement ou un e-mail peut-il partir deux fois ?",
			"La qualité des réponses de l'IA sur des questions d'exemple.",
			"Les pannes : que voit l'utilisateur quand l'IA ne répond pas ?",
			"Les échanges entre plusieurs services : contrats, messages en double, droits transmis.",
			"Les failles connues des dépendances : utilisez un outil dédié, comme OWASP Dependency-Check.",
			"Les secrets déjà présents dans l'historique Git.",
			"Le serveur et le réseau : HTTPS, proxy, sauvegardes, surveillance.");

	static Report create(String name, String version, Project project, Set<String> ignoredRules) {
		List<Result> results = Stream.of(SecurityRules.ALL, QualityRules.ALL).flatMap(List::stream)
			.map((rule) -> run(rule, project, ignoredRules)).toList();
		List<String> unreadable = new ArrayList<>(project.sources().unreadable());
		unreadable.addAll(project.settings().unreadable());
		return new Report(name, version, Instant.now().toString(), project.classes().size(), project.sources().units().size(), results,
				unreadable, NOT_COVERED);
	}

	private static Result run(Rule rule, Project project, Set<String> ignoredRules) {
		if (ignoredRules.contains(rule.id())) {
			return result(rule, Status.IGNORED, "Ignorée par le réglage ignoredRules.", List.of());
		}
		try {
			Rule.Outcome outcome = rule.check().apply(project);
			if (outcome.skipped() != null) {
				return result(rule, Status.NOT_APPLICABLE, outcome.skipped(), List.of());
			}
			List<Finding> findings = outcome.findings().stream().distinct()
				.sorted(Comparator.comparing(Finding::certain).thenComparing(Finding::severity).reversed()
					.thenComparing(Finding::file).thenComparing(Finding::line)).toList();
			Status status = findings.isEmpty() ? Status.OK
					: findings.stream().anyMatch(Finding::certain) ? Status.PROBLEM : Status.TO_CHECK;
			return result(rule, status, null, findings);
		}
		catch (RuntimeException ex) {
			// Une règle en panne ne doit ni casser le build, ni passer pour une règle réussie.
			return result(rule, Status.NOT_RUN, "Erreur pendant le contrôle : " + ex, List.of());
		}
	}

	private static Result result(Rule rule, Status status, String note, List<Finding> findings) {
		return new Result(rule.id(), rule.theme(), rule.title(), status, rule.why(), rule.fix(), note, findings);
	}

	List<Finding> findings() {
		return this.results.stream().flatMap((result) -> result.findings().stream()).toList();
	}

	long count(boolean certain) {
		return findings().stream().filter((finding) -> finding.certain() == certain).count();
	}

	long count(Status status) {
		return this.results.stream().filter((result) -> result.status() == status).count();
	}

	/** Seuls les problèmes certains peuvent arrêter un build. */
	long blocking(Severity minimum) {
		return findings().stream().filter((finding) -> finding.certain() && finding.severity().compareTo(minimum) >= 0).count();
	}

	String summary() {
		return String.format(Locale.FRENCH, "%d problème(s), %d point(s) à vérifier", count(true), count(false));
	}

}
