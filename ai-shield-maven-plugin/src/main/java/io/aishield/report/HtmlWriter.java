package io.aishield.report;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import io.aishield.report.Report.Result;
import io.aishield.report.Report.Status;

/** Rapport en une seule page, sans script ni fichier externe : il s'ouvre hors ligne. */
final class HtmlWriter {

	private static final DateTimeFormatter DATE = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.LONG, FormatStyle.SHORT)
		.withLocale(Locale.FRENCH);

	private static final String STYLE = """
			:root{color-scheme:light dark;--bg:#f6f7f9;--card:#fff;--text:#1c2430;--muted:#5b6675;--line:#dde2e8;
			--high:#b3261e;--medium:#8a5300;--low:#35608f;--ok:#1e6b3a}
			@media(prefers-color-scheme:dark){:root{--bg:#14181e;--card:#1d232b;--text:#e7ebf0;--muted:#a3adba;--line:#343d49;
			--high:#ff9d94;--medium:#f2bd6b;--low:#9cc4ef;--ok:#8ad3a4}}
			*{box-sizing:border-box}body{margin:0;background:var(--bg);color:var(--text);font:16px/1.5 system-ui,"Segoe UI",sans-serif}
			main{max-width:960px;margin:auto;padding:32px 16px 64px}h1{font-size:28px;margin:0;line-height:1.25}h2{font-size:20px;margin:40px 0 12px}
			h3{font-size:17px;margin:0}p{margin:6px 0}.muted{color:var(--muted)}
			.totals{display:flex;flex-wrap:wrap;gap:12px;margin:24px 0;padding:0;list-style:none}
			.totals li{flex:1 1 140px;background:var(--card);border:1px solid var(--line);border-radius:8px;padding:12px 16px}
			.totals b{display:block;font-size:28px;line-height:1.2}
			.rule{background:var(--card);border:1px solid var(--line);border-radius:8px;padding:16px;margin:0 0 12px}
			.rule header{display:flex;flex-wrap:wrap;gap:4px 12px;align-items:baseline;justify-content:space-between}
			.rule ul{margin:12px 0;padding:0;list-style:none}.rule li{border-top:1px solid var(--line);padding:10px 0}
			.tag{font-weight:600}.HIGH{color:var(--high)}.MEDIUM{color:var(--medium)}.LOW{color:var(--low)}.OK{color:var(--ok)}
			code{font:14px/1.4 ui-monospace,Consolas,monospace;overflow-wrap:anywhere}
			table{width:100%;border-collapse:collapse;background:var(--card);border:1px solid var(--line)}
			td{padding:8px 12px;border-top:1px solid var(--line);vertical-align:top}td:first-child{white-space:nowrap}
			@media print{body{background:#fff}.rule{break-inside:avoid}}
			""";

	private HtmlWriter() {
	}

	static String write(Report report) {
		StringBuilder html = new StringBuilder(32_000);
		html.append("<!doctype html>\n<html lang=\"fr\"><head><meta charset=\"utf-8\">")
			.append("<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\"><title>Rapport AI Shield : ")
			.append(escape(report.project())).append("</title><style>").append(STYLE).append("</style></head><body><main>");
		html.append("<h1>Rapport qualité et sécurité : ").append(escape(report.project())).append("</h1><p class=\"muted\">Version ")
			.append(escape(report.version())).append(", contrôlée le ").append(DATE.format(Instant.parse(report.createdAt()).atZone(ZoneId.systemDefault())))
			.append(". ").append(report.classes()).append(" classes et ").append(report.sourceFiles()).append(" fichiers Java lus.</p>");
		html.append("<ul class=\"totals\">");
		total(html, report.count(true), "problèmes");
		total(html, report.count(false), "points à vérifier");
		total(html, report.count(Status.OK), "règles sans rien trouver");
		total(html, report.count(Status.NOT_APPLICABLE), "règles sans objet ici");
		html.append("</ul><p><b>Problème</b> : le code le montre. <b>À vérifier</b> : le code ne suffit pas à conclure, une personne doit regarder.</p>");
		unreadable(html, report.unreadableFiles());

		section(html, report, Status.PROBLEM, "Problèmes à corriger");
		section(html, report, Status.TO_CHECK, "Points à vérifier");
		if (report.findings().isEmpty()) {
			html.append("<h2>Aucun point relevé</h2><p>Les règles automatiques n'ont rien trouvé. Cela ne prouve pas que l'application est sûre : lisez la partie suivante.</p>");
		}
		html.append("<h2>Ce que ce rapport ne contrôle pas</h2><p>Une personne doit encore regarder ces points :</p><ul>");
		report.notCovered().forEach((point) -> html.append("<li>").append(escape(point)).append("</li>"));
		html.append("</ul>");
		others(html, report);
		return html.append("</main></body></html>\n").toString();
	}

	private static void total(StringBuilder html, long count, String label) {
		html.append("<li><b>").append(count).append("</b>").append(label).append("</li>");
	}

	private static void unreadable(StringBuilder html, List<String> files) {
		if (!files.isEmpty()) {
			html.append("<p class=\"HIGH\"><b>Fichiers non lus, donc non contrôlés :</b> <code>")
				.append(escape(String.join(", ", files))).append("</code></p>");
		}
	}

	private static void section(StringBuilder html, Report report, Status status, String title) {
		List<Result> results = report.results().stream().filter((result) -> result.status() == status)
			.sorted(Comparator.comparing((Result result) -> worst(result)).reversed()).toList();
		if (results.isEmpty()) {
			return;
		}
		html.append("<h2>").append(title).append("</h2>");
		for (Result result : results) {
			html.append("<section class=\"rule\"><header><h3>").append(escape(result.title())).append("</h3><span class=\"muted\">")
				.append(result.theme()).append(", ").append(result.id()).append("</span></header><p>").append(escape(result.why()))
				.append("</p><ul>");
			for (Finding finding : result.findings()) {
				html.append("<li><span class=\"tag ").append(finding.severity()).append("\">").append(finding.severity().label)
					.append(finding.certain() ? "" : ", à vérifier").append("</span> <code>").append(escape(finding.location()))
					.append("</code><br>").append(escape(finding.message())).append("</li>");
			}
			html.append("</ul><p><b>Correction :</b> ").append(escape(result.fix())).append("</p></section>");
		}
	}

	private static Severity worst(Result result) {
		return result.findings().stream().map(Finding::severity).max(Comparator.naturalOrder()).orElse(Severity.LOW);
	}

	private static void others(StringBuilder html, Report report) {
		html.append("<h2>Les autres règles</h2><table>");
		for (Result result : report.results()) {
			if (result.findings().isEmpty()) {
				html.append("<tr><td class=\"").append(result.status() == Status.OK ? "OK" : "muted").append("\">").append(result.status().label)
					.append("</td><td>").append(escape(result.title())).append(" <span class=\"muted\">(").append(result.id()).append(")")
					.append((result.note() != null) ? "<br>" + escape(result.note()) : "").append("</span></td></tr>");
			}
		}
		html.append("</table>");
	}

	static String escape(String text) {
		return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
	}

}
