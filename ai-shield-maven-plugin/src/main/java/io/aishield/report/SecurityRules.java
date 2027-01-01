package io.aishield.report;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.body.Parameter;
import com.github.javaparser.ast.expr.BinaryExpr;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.LiteralExpr;
import com.github.javaparser.ast.expr.LiteralStringValueExpr;
import com.github.javaparser.ast.expr.MethodCallExpr;
import com.github.javaparser.ast.expr.NameExpr;
import com.github.javaparser.ast.expr.ObjectCreationExpr;
import com.github.javaparser.ast.expr.StringLiteralExpr;
import com.github.javaparser.ast.expr.TextBlockLiteralExpr;
import com.tngtech.archunit.core.domain.JavaAccess;
import com.tngtech.archunit.core.domain.JavaAnnotation;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaCodeUnit;
import com.tngtech.archunit.core.domain.JavaField;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.domain.JavaParameter;

import static io.aishield.report.Finding.problem;
import static io.aishield.report.Finding.toCheck;
import static io.aishield.report.Rule.SECURITY;
import static io.aishield.report.Rule.SHIELD;
import static io.aishield.report.Rule.Outcome.notApplicable;
import static io.aishield.report.Severity.HIGH;
import static io.aishield.report.Severity.LOW;
import static io.aishield.report.Severity.MEDIUM;

/** Règles du guide « verifier » qui peuvent être contrôlées dans le code. */
final class SecurityRules {

	static final List<Rule> ALL = List.of(
			new Rule("SEC-01", SECURITY, "Accès sans connexion",
					"Un point d'accès ouvert à tous laisse n'importe qui utiliser l'application, et payer l'IA à vos frais.",
					"Réservez permitAll aux pages vraiment publiques, et terminez par anyRequest().authenticated().",
					SecurityRules::openAccess),
			new Rule("SEC-02", SECURITY, "Protection CSRF désactivée",
					"Avec une connexion par session, un autre site peut agir à la place de l'utilisateur.",
					"Gardez la protection CSRF, ou passez l'API en mode STATELESS avec un jeton.", SecurityRules::csrf),
			new Rule("SEC-03", SECURITY, "Mots de passe de test",
					"Un mot de passe écrit dans le code ou stocké sans chiffrement est facile à retrouver.",
					"Utilisez un vrai annuaire d'utilisateurs et un PasswordEncoder comme BCrypt.",
					SecurityRules::testPasswords),
			new Rule("SEC-04", SECURITY, "Droits des outils d'IA",
					"Le modèle peut être trompé. Seul un contrôle du rôle dans l'outil empêche une action interdite.",
					"Ajoutez @PreAuthorize sur l'outil, ou passez-le par ShieldTools.protect avec une règle et des rôles.",
					SecurityRules::toolRights),
			new Rule("SEC-05", SECURITY, "Actions sensibles sans validation humaine",
					"Une suppression, un paiement ou un envoi décidé par le modèle peut être impossible à annuler.",
					"Demandez une confirmation à une personne avant l'action, par exemple avec human-approval: true.",
					SecurityRules::sensitiveTools),
			new Rule("SEC-06", SECURITY, "Taille des messages envoyés à l'IA",
					"Un texte sans limite coûte cher et facilite les attaques.",
					"Ajoutez @Size(max = …) sur le texte reçu, et @Valid sur l'objet qui le contient.",
					SecurityRules::messageSize),
			new Rule("SEC-07", SECURITY, "Instructions système mélangées à d'autres textes",
					"Un texte ajouté aux instructions système peut les remplacer.",
					"Gardez des instructions fixes, et passez le texte de l'utilisateur dans user(…).",
					SecurityRules::systemPrompt),
			new Rule("SEC-08", SECURITY, "Réponse de l'IA affichée en HTML",
					"Une réponse peut contenir du code qui s'exécute dans le navigateur.",
					"Renvoyez du JSON ou du texte, et échappez la réponse avant de l'afficher.", SecurityRules::htmlAnswer),
			new Rule("SEC-09", SECURITY, "Requêtes SQL assemblées avec du texte",
					"Un texte ajouté à une requête peut la modifier (injection SQL).",
					"Utilisez des paramètres : ? ou :nom.", SecurityRules::sql),
			new Rule("SEC-10", SECURITY, "Limite de débit sur l'IA",
					"Sans limite, un seul compte peut faire exploser la facture.",
					"Ajoutez une limite par compte et un quota de jetons.", SecurityRules::rateLimit),
			new Rule("SEC-11", SECURITY, "Serveurs MCP",
					"Un serveur MCP donne des outils au modèle. Sans filtre, il peut en ajouter de nouveaux.",
					"Joignez-le en HTTPS et n'acceptez que les outils connus, avec un McpToolFilter.", SecurityRules::mcp),
			new Rule("SEC-12", SECURITY, "Secrets écrits en clair",
					"Un secret placé dans le dépôt est lisible par tous ceux qui y ont accès, même après son effacement.",
					"Remplacez ce secret, puis lisez le nouveau dans une variable d'environnement ou un coffre.",
					SecurityRules::secrets),
			new Rule("SEC-13", SECURITY, "Données sensibles dans les journaux",
					"Les messages des utilisateurs et les secrets restent longtemps dans les journaux.",
					"Écrivez un identifiant ou une durée, jamais le contenu.", SecurityRules::logs),
			new Rule("SEC-14", SECURITY, "Points d'accès Actuator",
					"Certains montrent la configuration ou la mémoire, donc des mots de passe.",
					"N'exposez que ceux qui servent, par exemple health et info.", SecurityRules::actuator),
			new Rule("SEC-15", SECURITY, "Adresse IP derrière un proxy",
					"Derrière un proxy, tous les visiteurs semblent avoir la même adresse : la limite par IP devient fausse.",
					"Si un proxy est utilisé, réglez server.forward-headers-strategy.", SecurityRules::proxy),
			new Rule("SHD-01", SHIELD, "Mode de protection",
					"Le mode observe signale les attaques sans les bloquer.",
					"En production, réglez ai-shield.mode: block.", SecurityRules::shieldMode),
			new Rule("SHD-02", SHIELD, "Règles des outils",
					"Une règle trop large annule la protection des outils.",
					"Gardez default-policy: deny et donnez des rôles à chaque outil.", SecurityRules::shieldTools),
			new Rule("SHD-03", SHIELD, "ChatClient protégé",
					"Un ChatClient sans ShieldAdvisor n'est pas contrôlé par AI Shield.",
					"Ajoutez ShieldAdvisor avec defaultAdvisors(…).", SecurityRules::shieldAdvisor));

	private static final Set<String> MATCHERS = Set.of("requestMatchers", "antMatchers", "mvcMatchers", "pathMatchers");

	private static final Set<String> SENSITIVE_WORDS = Set.of("supprimer", "supprime", "effacer", "efface", "annuler",
			"annule", "payer", "paie", "rembourser", "rembourse", "envoyer", "envoie", "exporter", "exporte", "virer",
			"transferer", "transfere", "delete", "remove", "cancel", "pay", "refund", "send", "export", "transfer",
			"purge", "drop", "charge", "wipe", "erase");

	private static final Pattern SECRET_NAME = Pattern.compile(
			".*(?:password|passwd|secret|secretkey|apikey|accesskey|privatekey|accesstoken|authtoken)|(?:.*\\.)?token|aishield\\.monitor\\.key");

	private static final Pattern KNOWN_SECRET = Pattern.compile("sk-[A-Za-z0-9_-]{20,}|AKIA[0-9A-Z]{16}|gh[pousr]_[A-Za-z0-9]{36}"
			+ "|github_pat_[A-Za-z0-9_]{50,}|AIza[0-9A-Za-z_-]{35}|xox[baprs]-[A-Za-z0-9-]{10,}|-----BEGIN [A-Z ]*PRIVATE KEY-----");

	private static final Pattern URL_PASSWORD = Pattern.compile("://[^/\\s:@$]+:[^/\\s:@${}]+@");

	private static final Pattern SQL = Pattern
		.compile("(?is)^\\s*(select\\s.+\\sfrom\\s|insert\\s+into\\s|update\\s+\\S+\\s+set\\s|delete\\s+from\\s).*");

	private static final Pattern SECRET_VARIABLE = Pattern
		.compile("(?i).*(password|passwd|motdepasse|secret|apikey|privatekey|accesstoken)|token|jeton|prompt|userprompt|usermessage");

	private SecurityRules() {
	}

	private static Rule.Outcome openAccess(Project project) {
		if (project.endpoints().isEmpty()) {
			return notApplicable("Aucun point d'accès web.");
		}
		List<Finding> findings = new ArrayList<>();
		List<Project.Endpoint> ai = project.aiEndpoints();
		if (!project.hasArtifact("spring-security", "starter-security")) {
			findings.add(toCheck(ai.isEmpty() ? MEDIUM : HIGH, Finding.Place.PROJECT,
					"Spring Security est absent : rien dans ce projet ne demande de connexion. Un autre système le fait-il ?"));
			return Rule.Outcome.of(findings);
		}
		for (Sources.Unit unit : project.sources().units()) {
			for (MethodCallExpr call : calls(unit, "permitAll")) {
				if (!(call.getScope().orElse(null) instanceof MethodCallExpr target)) {
					continue;
				}
				String name = target.getNameAsString();
				List<String> patterns = strings(target.getArguments());
				if (name.equals("anyRequest") || MATCHERS.contains(name) && patterns.contains("/**") && !hasVerb(target)) {
					boolean limited = enclosingMethod(call)
						.map((method) -> !method.findAll(MethodCallExpr.class,
								(other) -> other.getNameAsString().startsWith("securityMatcher")).isEmpty())
						.orElse(true) || conditional(call);
					String message = "Toutes les adresses de cette règle sont ouvertes sans connexion.";
					findings.add(limited ? toCheck(HIGH, unit.at(call), message + " Vérifiez à quelles adresses elle s'applique.")
							: problem(HIGH, unit.at(call), message));
				}
				else if (MATCHERS.contains(name)) {
					ai.stream()
						.filter((endpoint) -> verbMatches(target, endpoint))
						.flatMap((endpoint) -> endpoint.paths().stream())
						.filter((path) -> patterns.stream().anyMatch((pattern) -> matches(pattern, path)))
						.distinct()
						.forEach((path) -> findings.add(problem(HIGH, unit.at(call),
								"Le point d'accès à l'IA " + path + " est ouvert sans connexion.")));
				}
			}
			calls(unit, "ignoring").stream()
				.filter((call) -> call.getScope().map(Node::toString).orElse("").equals("web"))
				.forEach((call) -> findings.add(toCheck(MEDIUM, unit.at(call),
						"Des adresses sortent entièrement de Spring Security. Il ne devrait s'agir que de fichiers publics.")));
		}
		return Rule.Outcome.of(findings);
	}

	private static Rule.Outcome csrf(Project project) {
		if (!project.hasArtifact("spring-security", "starter-security")) {
			return notApplicable("Spring Security n'est pas utilisé.");
		}
		List<Finding> findings = new ArrayList<>();
		for (Sources.Unit unit : project.sources().units()) {
			for (MethodCallExpr call : calls(unit, "csrf")) {
				boolean disabled = call.getArguments().stream().anyMatch((argument) -> argument.toString().contains("disable"))
						|| call.getParentNode().filter((parent) -> parent instanceof MethodCallExpr next
								&& next.getNameAsString().equals("disable")).isPresent();
				String method = enclosingMethod(call).map(Node::toString).orElse("");
				if (!disabled || method.contains("STATELESS")) {
					continue;
				}
				if (method.contains("formLogin") || method.contains("oauth2Login")) {
					findings.add(problem(HIGH, unit.at(call), "CSRF est désactivé alors que la connexion utilise une session."));
				}
				else {
					findings.add(toCheck(MEDIUM, unit.at(call),
							"CSRF est désactivé sans mode STATELESS. Vérifiez qu'aucune session ni aucun cookie ne sert à la connexion."));
				}
			}
		}
		return Rule.Outcome.of(findings);
	}

	private static Rule.Outcome testPasswords(Project project) {
		List<Finding> findings = new ArrayList<>();
		for (Sources.Unit unit : project.sources().units()) {
			unit.tree().findAll(StringLiteralExpr.class, (text) -> text.getValue().startsWith("{noop}"))
				.forEach((text) -> findings.add(problem(HIGH, unit.at(text), "Compte avec un mot de passe écrit dans le code ({noop}).")));
			calls(unit, "withDefaultPasswordEncoder")
				.forEach((call) -> findings.add(problem(HIGH, unit.at(call), "withDefaultPasswordEncoder ne convient qu'à une démonstration.")));
			unit.tree().findAll(NameExpr.class, (name) -> name.getNameAsString().equals("NoOpPasswordEncoder"))
				.forEach((name) -> findings.add(problem(HIGH, unit.at(name), "NoOpPasswordEncoder garde les mots de passe sans les protéger.")));
		}
		return Rule.Outcome.of(findings);
	}

	private static Rule.Outcome toolRights(Project project) {
		List<JavaMethod> tools = project.aiTools();
		if (tools.isEmpty()) {
			return notApplicable("Aucun outil d'IA (@Tool, @McpTool).");
		}
		List<Finding> findings = new ArrayList<>();
		boolean annotationsUsed = project.methods().stream().anyMatch(SecurityRules::secured);
		if (annotationsUsed && project.classes().stream()
			.noneMatch((type) -> Project.annotated(type, "EnableMethodSecurity", "EnableGlobalMethodSecurity", "EnableReactiveMethodSecurity"))) {
			findings.add(toCheck(HIGH, Finding.Place.PROJECT,
					"Des méthodes portent @PreAuthorize ou @Secured, mais @EnableMethodSecurity est introuvable dans ce module. Sans elle, ces annotations n'ont aucun effet."));
		}
		Set<JavaCodeUnit> checked = project.reaching((access) -> checksRights(access));
		boolean shield = shieldProtects(project);
		for (JavaMethod tool : tools) {
			if (secured(tool) || checked.contains(tool) || shield) {
				continue;
			}
			findings.add(toCheck(tool.getRawParameterTypes().isEmpty() ? LOW : MEDIUM, project.at(tool),
					"L'outil « " + toolName(tool) + " » ne montre aucun contrôle du rôle ni du propriétaire de la donnée."));
		}
		return Rule.Outcome.of(findings);
	}

	private static boolean secured(JavaMethod method) {
		String[] names = { "PreAuthorize", "PostAuthorize", "Secured", "RolesAllowed" };
		return Project.annotated(method, names) || Project.annotated(method.getOwner(), names);
	}

	private static boolean checksRights(JavaAccess<?> access) {
		String owner = access.getTargetOwner().getName();
		return owner.startsWith("org.springframework.security.core.")
				|| owner.startsWith("org.springframework.security.authorization.")
				|| access.getTarget() instanceof com.tngtech.archunit.core.domain.AccessTarget.CodeUnitAccessTarget target
						&& target.resolveMember().filter(JavaMethod.class::isInstance).map(JavaMethod.class::cast)
							.filter(SecurityRules::secured).isPresent();
	}

	/** ShieldTools.protect refuse un outil sans règle, sauf si default-policy vaut allow (règle SHD-02). */
	private static boolean shieldProtects(Project project) {
		return project.usesShield() && project.methods().stream()
			.flatMap((method) -> Project.accesses(method).stream())
			.anyMatch((access) -> access.getTargetOwner().getName().equals("io.aishield.ShieldTools")
					&& access.getTarget().getName().equals("protect"));
	}

	private static Rule.Outcome sensitiveTools(Project project) {
		List<JavaMethod> tools = project.aiTools();
		if (tools.isEmpty()) {
			return notApplicable("Aucun outil d'IA (@Tool, @McpTool).");
		}
		Set<JavaCodeUnit> acting = project.reaching(SecurityRules::isSensitiveCall);
		boolean shield = shieldProtects(project);
		Map<String, Boolean> approvals = new LinkedHashMap<>();
		project.settings().items("ai-shield.tools.allowed").values().forEach((rule) -> value(rule, "name")
			.ifPresent((name) -> approvals.merge(name, value(rule, "humanapproval").orElse("").equals("true"), Boolean::logicalAnd)));
		boolean denied = project.settings().named("ai-shield.tools.default-policy").stream().noneMatch((entry) -> entry.is("allow"));
		List<Finding> findings = new ArrayList<>();
		for (JavaMethod tool : tools) {
			String name = toolName(tool);
			if (!acting.contains(tool) && words(name).noneMatch(SENSITIVE_WORDS::contains)) {
				continue;
			}
			if (shield && approvals.getOrDefault(name, denied)) {
				continue; // Validation humaine demandée, ou outil sans règle donc refusé.
			}
			findings.add(toCheck(HIGH, project.at(tool),
					"L'outil « " + name + " » semble faire une action sensible, et aucune validation humaine n'est visible."));
		}
		return Rule.Outcome.of(findings);
	}

	private static boolean isSensitiveCall(JavaAccess<?> access) {
		String owner = access.getTargetOwner().getName();
		String name = access.getTarget().getName();
		return name.startsWith("delete") && (owner.startsWith("org.springframework.data.") || access.getTargetOwner()
			.getAllRawInterfaces().stream().anyMatch((parent) -> parent.getName().startsWith("org.springframework.data.")))
				|| name.equals("send") && owner.startsWith("org.springframework.mail.");
	}

	private static Rule.Outcome messageSize(Project project) {
		List<Project.Endpoint> endpoints = project.aiEndpoints();
		if (endpoints.isEmpty()) {
			return notApplicable("Aucun point d'accès web n'appelle l'IA directement ou par le code du projet.");
		}
		List<Finding> findings = new ArrayList<>();
		if (project.uses("io.aishield.ShieldAdvisor")
				&& project.settings().named("ai-shield.input.enabled").stream().noneMatch((entry) -> entry.is("false"))) {
			return Rule.Outcome.of(findings); // ShieldAdvisor limite déjà la longueur.
		}
		for (Project.Endpoint endpoint : endpoints) {
			for (JavaParameter parameter : endpoint.method().getParameters()) {
				int index = parameter.getIndex();
				JavaClass type = parameter.getRawType();
				if (type.getName().equals("java.lang.String")) {
					if (!endpoint.parameterAnnotated(index, "Size", "Length", "Pattern", "PathVariable", "RequestHeader", "CookieValue")) {
						findings.add(problem(MEDIUM, project.at(endpoint.method()),
								"Le texte reçu par « " + endpoint.method().getName() + " » n'a pas de taille maximale."));
					}
				}
				else if (project.isProjectClass(type) && endpoint.parameterAnnotated(index, "RequestBody", "ModelAttribute")) {
					List<String> unlimited = type.getFields().stream()
						.filter((field) -> field.getRawType().getName().equals("java.lang.String"))
						.filter((field) -> !Project.annotated(field, "Size", "Length", "Pattern"))
						.map(JavaField::getName).toList();
					if (!endpoint.parameterAnnotated(index, "Valid", "Validated")) {
						findings.add(problem(MEDIUM, project.at(endpoint.method()),
								"« " + type.getSimpleName() + " » est reçu sans @Valid : ses limites éventuelles ne sont pas appliquées."));
					}
					else if (!unlimited.isEmpty()) {
						findings.add(toCheck(MEDIUM, project.at(type),
								"Sans taille maximale : " + String.join(", ", unlimited) + ". Ces textes arrivent-ils jusqu'à l'IA ?"));
					}
				}
			}
		}
		return Rule.Outcome.of(findings.stream().distinct().toList());
	}

	private static Rule.Outcome systemPrompt(Project project) {
		if (!project.usesAi()) {
			return notApplicable("Aucune IA détectée.");
		}
		List<Finding> findings = new ArrayList<>();
		for (Sources.Unit unit : project.sources().units()) {
			List<Expression> prompts = new ArrayList<>();
			unit.tree().findAll(MethodCallExpr.class, (call) -> Set.of("system", "defaultSystem").contains(call.getNameAsString()))
				.forEach((call) -> prompts.addAll(call.getArguments()));
			unit.tree().findAll(ObjectCreationExpr.class,
					(created) -> Set.of("SystemMessage", "SystemPromptTemplate").contains(created.getType().getNameAsString()))
				.forEach((created) -> prompts.addAll(created.getArguments()));
			for (Expression prompt : prompts) {
				List<Expression> added = addedText(prompt);
				if (added.isEmpty()) {
					continue;
				}
				boolean fromWeb = enclosingMethod(prompt).filter((method) -> method.getAnnotations().stream()
					.anyMatch((annotation) -> annotation.getNameAsString().endsWith("Mapping"))
						&& added.stream().anyMatch((text) -> isParameter(text, method))).isPresent();
				findings.add(fromWeb
						? problem(HIGH, unit.at(prompt), "Un texte reçu de l'utilisateur est ajouté aux instructions système.")
						: toCheck(MEDIUM, unit.at(prompt),
								"Un texte variable est ajouté aux instructions système. Vérifiez qu'il ne vient ni d'un utilisateur ni d'un document."));
			}
		}
		return Rule.Outcome.of(findings);
	}

	private static Rule.Outcome htmlAnswer(Project project) {
		if (project.aiEndpoints().isEmpty()) {
			return notApplicable("Aucun point d'accès web n'appelle l'IA.");
		}
		return Rule.Outcome.of(project.aiEndpoints().stream()
			.filter((endpoint) -> endpoint.produces().stream().anyMatch((type) -> type.startsWith("text/html")))
			.map((endpoint) -> toCheck(HIGH, project.at(endpoint.method()),
					"« " + endpoint.method().getName() + " » appelle l'IA et renvoie du HTML. La réponse est-elle échappée ?"))
			.toList());
	}

	private static Rule.Outcome sql(Project project) {
		List<Finding> findings = new ArrayList<>();
		for (Sources.Unit unit : project.sources().units()) {
			for (Expression text : unit.tree().findAll(Expression.class, SecurityRules::isWholeText)) {
				if (!SQL.matcher(firstText(text)).matches()) {
					continue;
				}
				List<Expression> added = addedText(text);
				if (added.isEmpty()) {
					continue;
				}
				boolean parameter = enclosingMethod(text).filter((method) -> added.stream()
					.anyMatch((part) -> isTextParameter(part, method))).isPresent();
				findings.add(parameter
						? problem(HIGH, unit.at(text), "Un texte reçu en paramètre est collé dans une requête SQL.")
						: toCheck(HIGH, unit.at(text), "Une valeur est collée dans une requête SQL. Vérifiez son origine."));
			}
		}
		return Rule.Outcome.of(findings);
	}

	private static Rule.Outcome rateLimit(Project project) {
		if (project.aiEndpoints().isEmpty()) {
			return notApplicable("Aucun point d'accès web n'appelle l'IA.");
		}
		boolean shield = project.usesShield()
				&& project.settings().named("ai-shield.rate-limit.enabled").stream().noneMatch((entry) -> entry.is("false"));
		boolean limiter = project.classes().stream()
			.anyMatch((type) -> type.getDirectDependenciesFromSelf().stream().anyMatch((dependency) -> {
				String name = dependency.getTargetClass().getName();
				return name.startsWith("io.github.bucket4j.") || name.contains("resilience4j.ratelimiter")
						|| name.endsWith(".RateLimiter");
			})) || project.hasArtifact("bucket4j-spring-boot-starter");
		return Rule.Outcome.of((shield || limiter) ? List.of() : project.aiEndpoints().stream()
			.map((endpoint) -> toCheck(MEDIUM, project.at(endpoint.method()),
					"Aucune limite de débit n'est visible pour « " + endpoint.method().getName() + " ». Est-elle placée devant l'application ?"))
			.toList());
	}

	private static Rule.Outcome mcp(Project project) {
		List<Settings.Entry> connections = project.settings().under("spring.ai.mcp.client.").stream()
			.filter((entry) -> entry.key().endsWith(".url") || entry.key().endsWith(".command")).toList();
		if (connections.isEmpty()) {
			return notApplicable("Aucun serveur MCP déclaré dans la configuration.");
		}
		List<Finding> findings = new ArrayList<>();
		connections.stream().filter((entry) -> entry.key().endsWith(".url"))
			.filter((entry) -> Optional.ofNullable(entry.knownValue()).filter(SecurityRules::clearHttp).isPresent())
			.forEach((entry) -> findings.add(problem(HIGH, entry.place(), "Serveur MCP joint en HTTP, sans chiffrement.")));
		boolean filtered = project.classes().stream().flatMap((type) -> type.getDirectDependenciesFromSelf().stream())
			.anyMatch((dependency) -> dependency.getTargetClass().getName().startsWith("org.springframework.ai.mcp.")
					&& dependency.getTargetClass().getName().endsWith("ToolFilter"));
		if (!filtered && !shieldProtects(project)) {
			findings.add(toCheck(MEDIUM, connections.get(0).place(), "Aucun filtre des outils MCP n'est visible."));
		}
		return Rule.Outcome.of(findings);
	}

	private static boolean clearHttp(String url) {
		return url.toLowerCase(Locale.ROOT).matches("http://(?!localhost|127\\.|\\[::1]|host\\.docker\\.internal).*");
	}

	/** Ne cite jamais la valeur trouvée. */
	private static Rule.Outcome secrets(Project project) {
		List<Finding> findings = new ArrayList<>();
		for (Settings.Entry entry : project.settings().all()) {
			String value = entry.knownValue();
			if (KNOWN_SECRET.matcher(entry.value()).find() || URL_PASSWORD.matcher(entry.value()).find()) {
				findings.add(problem(HIGH, entry.place(), "« " + entry.name() + " » contient une clé ou un mot de passe en clair."));
			}
			else if (SECRET_NAME.matcher(entry.key().replaceAll("\\[\\d+]$", "")).matches()
					&& value != null && !harmless(value)) {
				boolean fallback = entry.value().contains("${");
				findings.add((entry.local() || fallback)
						? toCheck(MEDIUM, entry.place(), "« " + entry.name() + " » a "
								+ (fallback ? "une valeur par défaut écrite" : "une valeur écrite") + " dans le fichier. Sert-elle ailleurs qu'en local ?")
						: problem(HIGH, entry.place(), "« " + entry.name() + " » est écrit en clair."));
			}
		}
		for (Sources.Unit unit : project.sources().units()) {
			unit.tree().findAll(LiteralStringValueExpr.class, (text) -> KNOWN_SECRET.matcher(text.getValue()).find())
				.forEach((text) -> findings.add(problem(HIGH, unit.at(text), "Ce texte ressemble à une clé d'accès.")));
		}
		return Rule.Outcome.of(findings);
	}

	private static boolean harmless(String value) {
		return value.isEmpty() || value.matches("(?i)true|false|null|\\d{1,3}|(classpath|file|vault|optional):.*|\\{cipher}.*");
	}

	private static Rule.Outcome logs(Project project) {
		List<Finding> findings = new ArrayList<>();
		for (Settings.Entry entry : project.settings().under("spring.ai.")) {
			if (entry.key().matches(".*\\.(logprompt|logcompletion|logqueryresponse|includecontent|includeprompt|includecompletion)")
					&& entry.is("true") && !entry.local()) {
				findings.add(problem(MEDIUM, entry.place(), "« " + entry.name() + " » écrit le contenu des échanges avec l'IA."));
			}
		}
		for (Sources.Unit unit : project.sources().units()) {
			unit.tree().findAll(NameExpr.class, (name) -> name.getNameAsString().equals("SimpleLoggerAdvisor"))
				.forEach((name) -> findings.add(loggerAdvisor(unit, name)));
			unit.tree().findAll(ObjectCreationExpr.class, (created) -> created.getType().getNameAsString().equals("SimpleLoggerAdvisor"))
				.forEach((created) -> findings.add(loggerAdvisor(unit, created)));
			unit.tree().findAll(MethodCallExpr.class, SecurityRules::isLogCall).forEach((call) -> call.getArguments().stream()
				.map(SecurityRules::variableName)
				.filter((name) -> SECRET_VARIABLE.matcher(name).matches())
				.forEach((name) -> findings.add(toCheck(MEDIUM, unit.at(call),
						"La variable « " + name + " » est écrite dans le journal. Contient-elle un secret ou un message ?"))));
		}
		return Rule.Outcome.of(findings);
	}

	private static Finding loggerAdvisor(Sources.Unit unit, Node node) {
		return toCheck(MEDIUM, unit.at(node), "SimpleLoggerAdvisor écrit les échanges complets quand le niveau DEBUG est actif.");
	}

	private static boolean isLogCall(MethodCallExpr call) {
		return Set.of("trace", "debug", "info", "warn", "error").contains(call.getNameAsString())
				&& call.getScope().map(Node::toString).orElse("").matches("(?i)(this\\.)?_?log(ger)?");
	}

	/** {@code motDePasse}, {@code this.motDePasse}, {@code compte.getMotDePasse()} donnent tous le même nom. */
	private static String variableName(Expression expression) {
		if (expression instanceof NameExpr name) {
			return name.getNameAsString();
		}
		if (expression.isFieldAccessExpr()) {
			return expression.asFieldAccessExpr().getNameAsString();
		}
		if (expression instanceof MethodCallExpr call && call.getArguments().isEmpty()) {
			return call.getNameAsString().replaceFirst("^get(?=[A-Z])", "");
		}
		return "";
	}

	private static Rule.Outcome actuator(Project project) {
		if (!project.hasArtifact("spring-boot-actuator", "starter-actuator")) {
			return notApplicable("Actuator n'est pas utilisé.");
		}
		List<Finding> findings = new ArrayList<>();
		List<Settings.Entry> excluded = project.settings().listed("management.endpoints.web.exposure.exclude");
		for (Settings.Entry entry : project.settings().listed("management.endpoints.web.exposure.include")) {
			if (entry.local() || entry.knownValue() == null) {
				continue;
			}
			Set<String> names = Arrays.stream(entry.knownValue().split("[,\\s]+")).collect(Collectors.toCollection(HashSet::new));
			excluded.stream().filter((other) -> other.knownValue() != null)
				.forEach((other) -> names.removeAll(Arrays.asList(other.knownValue().split("[,\\s]+"))));
			if (names.contains("*")) {
				findings.add(problem(HIGH, entry.place(), "Tous les points d'accès Actuator sont exposés."));
			}
			names.retainAll(Set.of("heapdump", "env", "configprops", "threaddump", "shutdown"));
			if (!names.isEmpty()) {
				findings.add(problem(names.contains("heapdump") || names.contains("shutdown") ? HIGH : MEDIUM, entry.place(),
						"Point d'accès sensible exposé : " + String.join(", ", names.stream().sorted().toList()) + "."));
			}
		}
		project.settings().named("management.endpoint.env.show-values", "management.endpoint.configprops.show-values").stream()
			.filter((entry) -> entry.is("always") && !entry.local())
			.forEach((entry) -> findings.add(problem(HIGH, entry.place(), "Les valeurs de la configuration sont affichées.")));
		project.settings().named("management.endpoint.health.show-details").stream()
			.filter((entry) -> entry.is("always") && !entry.local())
			.forEach((entry) -> findings.add(toCheck(LOW, entry.place(), "Le détail de l'état de santé est visible par tous.")));
		return Rule.Outcome.of(findings);
	}

	private static Rule.Outcome proxy(Project project) {
		boolean byAddress = project.usesShield() || project.classes().stream()
			.flatMap((type) -> type.getMethodCallsFromSelf().stream())
			.anyMatch((call) -> call.getTarget().getName().equals("getRemoteAddr"));
		if (!byAddress) {
			return notApplicable("L'adresse IP n'est pas utilisée.");
		}
		return Rule.Outcome.of(project.settings().named("server.forward-headers-strategy").isEmpty()
				? List.of(toCheck(LOW, Finding.Place.PROJECT, "server.forward-headers-strategy n'est pas réglé. Un proxy est-il placé devant l'application ?"))
				: List.of());
	}

	private static Rule.Outcome shieldMode(Project project) {
		if (!project.usesShield()) {
			return notApplicable("La librairie AI Shield n'est pas utilisée.");
		}
		List<Settings.Entry> modes = project.settings().named("ai-shield.mode");
		List<Finding> findings = new ArrayList<>();
		project.settings().named("ai-shield.enabled").stream().filter((entry) -> entry.is("false") && !entry.local())
			.forEach((entry) -> findings.add(problem(HIGH, entry.place(), "AI Shield est désactivé.")));
		if (modes.isEmpty()) {
			findings.add(toCheck(MEDIUM, Finding.Place.PROJECT, "ai-shield.mode n'est pas réglé : le mode par défaut, observe, ne bloque rien."));
		}
		modes.stream().filter((entry) -> entry.is("observe") && !entry.local())
			.forEach((entry) -> findings.add(toCheck(MEDIUM, entry.place(), "Le mode observe ne bloque rien. Est-ce voulu en production ?")));
		return Rule.Outcome.of(findings);
	}

	private static Rule.Outcome shieldTools(Project project) {
		if (!project.usesShield()) {
			return notApplicable("La librairie AI Shield n'est pas utilisée.");
		}
		List<Finding> findings = new ArrayList<>();
		project.settings().named("ai-shield.tools.default-policy").stream().filter((entry) -> entry.is("allow"))
			.forEach((entry) -> findings.add(problem(HIGH, entry.place(), "Un outil sans règle est autorisé.")));
		project.settings().items("ai-shield.tools.allowed").values().stream()
			.filter((rule) -> rule.stream().noneMatch((entry) -> entry.key().contains("].roles") && !entry.value().isBlank()))
			.forEach((rule) -> findings.add(problem(MEDIUM, rule.get(0).place(),
					"L'outil « " + value(rule, "name").orElse("?") + " » est autorisé pour tout le monde, car sa règle n'a pas de rôle.")));
		return Rule.Outcome.of(findings);
	}

	private static Rule.Outcome shieldAdvisor(Project project) {
		if (!project.usesShield()) {
			return notApplicable("La librairie AI Shield n'est pas utilisée.");
		}
		return Rule.Outcome.of(project.classes().stream()
			.filter((type) -> !Project.uses(type, "io.aishield.ShieldAdvisor"))
			.flatMap((type) -> type.getMethodCallsFromSelf().stream())
			.filter((call) -> call.getTargetOwner().getName().equals("org.springframework.ai.chat.client.ChatClient$Builder")
					&& call.getTarget().getName().equals("build"))
			.map((call) -> problem(HIGH, project.at(call), "Ce ChatClient est créé sans ShieldAdvisor."))
			.toList());
	}

	// Outils de lecture du code source

	/** La classe n'est active que dans certains cas : {@code @Profile}, {@code @ConditionalOnProperty}… */
	private static boolean conditional(Node node) {
		return node.findAncestor(com.github.javaparser.ast.body.ClassOrInterfaceDeclaration.class)
			.filter((type) -> type.getAnnotations().stream().map((annotation) -> annotation.getName().getIdentifier())
				.anyMatch((name) -> name.equals("Profile") || name.startsWith("Conditional"))).isPresent();
	}

	static List<MethodCallExpr> calls(Sources.Unit unit, String name) {
		return unit.tree().findAll(MethodCallExpr.class, (call) -> call.getNameAsString().equals(name));
	}

	static Optional<MethodDeclaration> enclosingMethod(Node node) {
		return node.findAncestor(MethodDeclaration.class);
	}

	private static List<String> strings(NodeList<Expression> arguments) {
		return arguments.stream()
			.flatMap((argument) -> argument.findAll(StringLiteralExpr.class).stream())
			.map(StringLiteralExpr::getValue)
			.toList();
	}

	private static boolean hasVerb(MethodCallExpr matcher) {
		return matcher.getArguments().stream().anyMatch((argument) -> argument.toString().startsWith("HttpMethod."));
	}

	private static boolean verbMatches(MethodCallExpr matcher, Project.Endpoint endpoint) {
		return !hasVerb(matcher) || endpoint.verbs().isEmpty() || endpoint.verbs().stream()
			.anyMatch((verb) -> matcher.getArguments().get(0).toString().equals("HttpMethod." + verb));
	}

	/** Motifs Spring : {@code **} pour plusieurs niveaux, {@code *} et {@code {nom}} pour un seul. */
	static boolean matches(String pattern, String path) {
		String regex = Arrays.stream(pattern.split("(?=/)")).map((part) -> part.equals("/**") ? "(/.*)?"
				: Arrays.stream(part.split("(?<=\\*)|(?=\\*)|(?=\\{)|(?<=})"))
					.map((piece) -> (piece.equals("*") || piece.startsWith("{")) ? "[^/]*" : Pattern.quote(piece))
					.collect(Collectors.joining()))
			.collect(Collectors.joining());
		return path.matches(regex);
	}

	/** Parties variables d'un texte assemblé avec +, String.format ou formatted. Les CONSTANTES ne comptent pas. */
	private static List<Expression> addedText(Expression expression) {
		List<Expression> parts = new ArrayList<>();
		if (expression instanceof BinaryExpr binary && binary.getOperator() == BinaryExpr.Operator.PLUS) {
			for (Expression side : List.of(binary.getLeft(), binary.getRight())) {
				if (side.isBinaryExpr() || side.isEnclosedExpr()) {
					parts.addAll(addedText(side));
				}
				else if (!isConstant(side)) {
					parts.add(side);
				}
			}
		}
		else if (expression.isEnclosedExpr()) {
			return addedText(expression.asEnclosedExpr().getInner());
		}
		else if (expression instanceof MethodCallExpr call
				&& (call.getNameAsString().equals("formatted") || call.toString().startsWith("String.format("))) {
			call.getArguments().stream().filter((argument) -> !isConstant(argument)).forEach(parts::add);
		}
		return parts;
	}

	private static boolean isConstant(Expression expression) {
		String name = expression.isFieldAccessExpr() ? expression.asFieldAccessExpr().getNameAsString()
				: expression.isNameExpr() ? expression.asNameExpr().getNameAsString() : "";
		return expression instanceof LiteralExpr || name.matches("[A-Z][A-Z0-9_]*");
	}

	/** Texte assemblé complet, et non un morceau d'un texte plus grand. */
	private static boolean isWholeText(Expression expression) {
		if (expression instanceof BinaryExpr binary) {
			return binary.getOperator() == BinaryExpr.Operator.PLUS
					&& expression.getParentNode().filter((parent) -> parent instanceof BinaryExpr).isEmpty();
		}
		return expression instanceof MethodCallExpr call
				&& (call.getNameAsString().equals("formatted") || call.toString().startsWith("String.format("));
	}

	private static String firstText(Expression expression) {
		return expression.findFirst(LiteralStringValueExpr.class, (text) -> text instanceof StringLiteralExpr
				|| text instanceof TextBlockLiteralExpr)
			.map((text) -> (text instanceof TextBlockLiteralExpr block) ? block.asString() : text.getValue())
			.orElse("");
	}

	private static boolean isParameter(Expression expression, MethodDeclaration method) {
		return expression.findAll(NameExpr.class).stream().anyMatch((name) -> method.getParameters().stream()
			.anyMatch((parameter) -> parameter.getNameAsString().equals(name.getNameAsString())));
	}

	private static boolean isTextParameter(Expression expression, MethodDeclaration method) {
		return method.getParameters().stream()
			.filter((parameter) -> parameter.getType().asString().equals("String"))
			.map(Parameter::getNameAsString)
			.anyMatch((name) -> expression.isNameExpr() && expression.asNameExpr().getNameAsString().equals(name));
	}

	private static String toolName(JavaMethod method) {
		JavaAnnotation<?> tool = Project.aiTool(method);
		return Project.values(tool, "name").stream().findFirst().orElse(method.getName());
	}

	private static Stream<String> words(String name) {
		String plain = Normalizer.normalize(name, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
		return Arrays.stream(plain.split("(?<=[a-z0-9])(?=[A-Z])|[_\\-.\\s]+")).map((word) -> word.toLowerCase(Locale.ROOT));
	}

	private static Optional<String> value(List<Settings.Entry> item, String field) {
		return item.stream().filter((entry) -> entry.key().endsWith("]." + field)).map(Settings.Entry::value).findFirst();
	}

}
