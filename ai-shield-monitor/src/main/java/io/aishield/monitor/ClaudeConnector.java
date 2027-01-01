package io.aishield.monitor;

import java.time.Duration;
import java.util.List;

import io.aishield.Control;
import io.aishield.Decision;

import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

/** Outils MCP proposés à Claude. Lecture seule : n'ajoutez ici aucune méthode qui modifie des données. */
@Component
class ClaudeConnector {

	private static final String MINUTES = "Période étudiée, en minutes jusqu'à maintenant (5 à 43200). 60 par défaut";

	private static final String APP = "Nom exact d'une application. Vide = toutes";

	record Totals(long blocked, long masked, long observed, long allowedTools) {
	}

	/** Les alertes et le trafic des applications portent toujours sur les 5 dernières minutes. */
	record Status(long periodMinutes, Totals totals, List<AppHealth.Alert> currentAlerts, List<AppHealth.AppView> apps) {
	}

	record Rules(long periodMinutes, List<MonitorStore.RuleRow> rules) {
	}

	record Events(long periodMinutes, boolean truncated, List<MonitorStore.EventRow> events) {
	}

	private final MonitorStore store;

	private final AppHealth health;

	ClaudeConnector(MonitorStore store, AppHealth health) {
		this.store = store;
		this.health = health;
	}

	@McpTool(name = "etat_securite", title = "État de la sécurité",
			description = "Vue d'ensemble : alertes en cours, applications en ligne ou non, et nombre d'actions bloquées, "
					+ "masquées ou observées sur la période. OBSERVED = aurait été bloqué ou masqué, mais l'application est en mode observation.",
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true,
					openWorldHint = false))
	Status status(@McpToolParam(description = MINUTES, required = false) Integer minutes,
			@McpToolParam(description = APP, required = false) String application) {
		Duration window = window(minutes);
		String app = app(application);
		long[] totals = new long[Decision.values().length];
		for (MonitorStore.CountRow row : this.store.counts(window, app)) {
			totals[Decision.valueOf(row.decision()).ordinal()] += row.occurrences();
		}
		AppHealth.Snapshot now = this.health.snapshot();
		return new Status(window.toMinutes(),
				new Totals(totals[Decision.BLOCKED.ordinal()], totals[Decision.MASKED.ordinal()],
						totals[Decision.OBSERVED.ordinal()], totals[Decision.ALLOWED.ordinal()]),
				now.alerts().stream().filter((a) -> app.isEmpty() || app.equals(a.app())).toList(),
				now.apps().stream().filter((a) -> app.isEmpty() || app.equals(a.name())).toList());
	}

	@McpTool(name = "principales_attaques", title = "Attaques les plus fréquentes",
			description = "Classement des règles déclenchées (bloquées, masquées ou observées), de la plus fréquente à la moins "
					+ "fréquente, avec l'outil visé et la dernière date.",
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true,
					openWorldHint = false))
	Rules topRules(@McpToolParam(description = MINUTES, required = false) Integer minutes,
			@McpToolParam(description = APP, required = false) String application,
			@McpToolParam(description = "Nombre de lignes, 1 à 50. 10 par défaut", required = false) Integer limite) {
		Duration window = window(minutes);
		return new Rules(window.toMinutes(), this.store.topRules(window, app(application), limit(limite, 10, 50)));
	}

	@McpTool(name = "evenements", title = "Journal des événements",
			description = "Journal détaillé, du plus récent au plus ancien. occurrences regroupe les répétitions rapprochées. "
					+ "userRef est un pseudonyme. truncated = true : il reste des événements plus anciens non affichés.",
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true,
					openWorldHint = false))
	Events events(@McpToolParam(description = MINUTES, required = false) Integer minutes,
			@McpToolParam(description = APP, required = false) String application,
			@McpToolParam(description = "Contrôle concerné. Vide = tous", required = false) Control controle,
			@McpToolParam(description = "Décision prise. Vide = toutes", required = false) Decision decision,
			@McpToolParam(description = "Nombre d'événements, 1 à 200. 50 par défaut", required = false) Integer limite) {
		Duration window = window(minutes);
		int limit = limit(limite, 50, 200);
		List<MonitorStore.EventRow> rows = this.store.events(window, app(application),
				(controle != null) ? controle.name() : "", (decision != null) ? decision.name() : "", limit + 1);
		boolean truncated = rows.size() > limit;
		return new Events(window.toMinutes(), truncated, truncated ? rows.subList(0, limit) : rows);
	}

	/** Un nom inconnu est une erreur : une réponse vide ferait croire qu'il n'y a aucune attaque. */
	private String app(String name) {
		if (name == null || name.isBlank()) {
			return "";
		}
		List<String> known = this.store.states().stream().map(MonitorStore.StateRow::app).toList();
		if (!known.contains(name)) {
			throw new IllegalArgumentException("Application inconnue. Applications connues : " + known);
		}
		return name;
	}

	private static Duration window(Integer minutes) {
		return Dashboard.window((minutes != null) ? minutes : 60);
	}

	private static int limit(Integer value, int byDefault, int max) {
		return Math.clamp((value != null) ? value : byDefault, 1, max);
	}

}
