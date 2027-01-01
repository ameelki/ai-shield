package io.aishield.report;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.body.TypeDeclaration;
import com.github.javaparser.ast.expr.LambdaExpr;
import com.github.javaparser.ast.expr.MethodCallExpr;
import com.github.javaparser.ast.stmt.DoStmt;
import com.github.javaparser.ast.stmt.ForEachStmt;
import com.github.javaparser.ast.stmt.ForStmt;
import com.github.javaparser.ast.stmt.WhileStmt;
import com.tngtech.archunit.core.domain.Dependency;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaCodeUnit;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.domain.JavaParameter;

import static io.aishield.report.Finding.problem;
import static io.aishield.report.Finding.toCheck;
import static io.aishield.report.Rule.QUALITY;
import static io.aishield.report.Rule.Outcome.notApplicable;
import static io.aishield.report.Severity.HIGH;
import static io.aishield.report.Severity.LOW;
import static io.aishield.report.Severity.MEDIUM;

/** Règles du guide « qualite » qui peuvent être contrôlées dans le code. */
final class QualityRules {

	static final List<Rule> ALL = List.of(
			new Rule("QUA-01", QUALITY, "Modules sans cycle",
					"Deux modules qui dépendent l'un de l'autre ne peuvent plus être modifiés séparément.",
					"Déplacez le code partagé, ou remplacez un des deux appels par un événement.", QualityRules::cycles),
			new Rule("QUA-02", QUALITY, "Règles métier indépendantes de Spring",
					"Une règle métier en Java simple se teste vite, sans base de données ni modèle.",
					"Déplacez les appels à Spring vers le service ou l'adaptateur.", QualityRules::domain),
			new Rule("QUA-03", QUALITY, "Place du modèle d'IA",
					"Un contrôleur qui appelle le modèle est difficile à tester et à changer de fournisseur.",
					"Placez l'appel derrière une interface qui porte le nom du besoin, comme ResumeDeCommande.",
					QualityRules::modelInController),
			new Rule("QUA-04", QUALITY, "Base de données bloquée pendant l'appel à l'IA",
					"Une transaction ouverte pendant un appel lent occupe une connexion et peut bloquer tout le monde.",
					"Appelez le modèle avant ou après la transaction.", QualityRules::transaction),
			new Rule("QUA-05", QUALITY, "Contrôleurs et base de données",
					"Un contrôleur qui lit la base passe à côté des règles et des droits placés dans le service.",
					"Passez par un service.", QualityRules::repositoryInController),
			new Rule("QUA-06", QUALITY, "Entités de base de données dans l'API",
					"L'API dévoile la structure de la base, et un client peut modifier des champs imprévus.",
					"Créez un type pour la requête et un autre pour la réponse.", QualityRules::entityInApi),
			new Rule("QUA-07", QUALITY, "Contrôle des données reçues",
					"Sans @Valid, les limites écrites sur l'objet reçu ne sont pas appliquées.",
					"Ajoutez @Valid au paramètre, et des limites sur ses champs.", QualityRules::validation),
			new Rule("QUA-08", QUALITY, "Listes et requêtes répétées",
					"Lire toute une table, ou faire une requête par ligne, devient très lent avec de vraies données.",
					"Utilisez une page de taille limitée, et chargez les données en une seule requête.", QualityRules::queries),
			new Rule("QUA-09", QUALITY, "Changements de la base de données",
					"Hibernate peut modifier ou effacer des tables sans trace ni retour possible.",
					"Utilisez Flyway ou Liquibase, et réglez ddl-auto sur validate ou none.", QualityRules::migrations),
			new Rule("QUA-10", QUALITY, "Durée maximale des appels à l'IA",
					"Un modèle qui ne répond pas peut bloquer toute l'application.",
					"Réglez une durée maximale pour le client HTTP ou le modèle.", QualityRules::timeouts),
			new Rule("QUA-11", QUALITY, "Nombre maximal de jetons",
					"Une réponse sans limite est lente et coûteuse.",
					"Réglez max-tokens, ou l'option équivalente de votre modèle.", QualityRules::tokens),
			new Rule("QUA-12", QUALITY, "Format des erreurs",
					"Un format unique aide les clients de l'API. Les détails internes aident un attaquant.",
					"Renvoyez un ProblemDetail depuis un @RestControllerAdvice, et gardez les détails dans les journaux.",
					QualityRules::errors),
			new Rule("QUA-13", QUALITY, "Réglages vérifiés au démarrage",
					"Un réglage absent ou absurde doit arrêter l'application au démarrage, pas en pleine utilisation.",
					"Ajoutez @Validated sur la classe @ConfigurationProperties.", QualityRules::settings),
			new Rule("QUA-14", QUALITY, "État de santé et IA",
					"Un contrôle de santé qui appelle le modèle coûte cher, et peut faire redémarrer l'application sans raison.",
					"Contrôlez la configuration, sans appeler le modèle.", QualityRules::health),
			new Rule("QUA-15", QUALITY, "Tests",
					"Sans test, une erreur n'est vue qu'en production.",
					"Commencez par les règles métier, puis testez chaque point d'accès et chaque outil avec chaque rôle.",
					QualityRules::tests),
			new Rule("QUA-16", QUALITY, "Image Docker",
					"Une image sans version fixe change sans prévenir, et un compte administrateur aggrave une attaque.",
					"Fixez la version de l'image, et ajoutez une ligne USER avec un compte sans droits.", QualityRules::docker));

	private static final Pattern DOCKER_FROM = Pattern.compile("(?i)FROM\\s+(?:--\\S+\\s+)*(\\S+)(?:\\s+AS\\s+(\\S+))?.*");

	private QualityRules() {
	}

	private static Rule.Outcome cycles(Project project) {
		String base = basePackage(project);
		if (base == null) {
			return notApplicable("Aucune classe @SpringBootApplication dans ce module : les limites des modules sont inconnues.");
		}
		Map<String, Map<String, Dependency>> links = new TreeMap<>();
		Set<String> modules = new TreeSet<>();
		for (JavaClass type : project.classes()) {
			String from = module(base, type);
			if (from == null) {
				continue;
			}
			modules.add(from);
			for (Dependency dependency : type.getDirectDependenciesFromSelf()) {
				String to = module(base, dependency.getTargetClass().getBaseComponentType());
				if (to != null && !to.equals(from) && project.isProjectClass(dependency.getTargetClass().getBaseComponentType())) {
					links.computeIfAbsent(from, (key) -> new TreeMap<>()).putIfAbsent(to, dependency);
				}
			}
		}
		if (modules.size() < 2) {
			return notApplicable("Le projet n'a pas plusieurs modules sous " + base + ".");
		}
		List<Finding> findings = new ArrayList<>();
		Set<String> done = new LinkedHashSet<>();
		for (String start : modules) {
			if (done.contains(start)) {
				continue;
			}
			Set<String> group = new TreeSet<>(reachable(start, links));
			group.removeIf((other) -> !reachable(other, links).contains(start));
			if (group.size() > 1) {
				done.addAll(group);
				Dependency example = group.stream().filter((name) -> !name.equals(start))
					.map((name) -> links.get(start).get(name)).filter((link) -> link != null).findFirst().orElseThrow();
				findings.add(problem(MEDIUM, new Finding.Place(project.at(example.getOriginClass()).file(),
						example.getSourceCodeLocation().getLineNumber()), "Ces modules dépendent les uns des autres : "
								+ String.join(", ", group) + "."));
			}
		}
		return Rule.Outcome.of(findings);
	}

	private static Set<String> reachable(String start, Map<String, Map<String, Dependency>> links) {
		Set<String> seen = new LinkedHashSet<>();
		List<String> queue = new ArrayList<>(List.of(start));
		while (!queue.isEmpty()) {
			for (String next : links.getOrDefault(queue.remove(0), Map.of()).keySet()) {
				if (seen.add(next)) {
					queue.add(next);
				}
			}
		}
		seen.add(start);
		return seen;
	}

	private static String basePackage(Project project) {
		return project.classes().stream().filter((type) -> Project.annotated(type, "SpringBootApplication"))
			.map(JavaClass::getPackageName).filter((name) -> !name.isEmpty()).findFirst().orElse(null);
	}

	private static String module(String base, JavaClass type) {
		String name = type.getPackageName();
		return name.startsWith(base + ".") ? name.substring(base.length() + 1).split("\\.")[0] : null;
	}

	private static Rule.Outcome domain(Project project) {
		List<JavaClass> domain = project.classes().stream()
			.filter((type) -> Stream.of(type.getPackageName().split("\\.")).anyMatch(Set.of("domain", "domaine", "metier")::contains))
			.toList();
		if (domain.isEmpty()) {
			return notApplicable("Aucun paquet nommé domain, domaine ou metier.");
		}
		List<Finding> findings = new ArrayList<>();
		for (JavaClass type : domain) {
			type.getDirectDependenciesFromSelf().stream()
				.filter((dependency) -> dependency.getTargetClass().getName().startsWith("org.springframework."))
				.filter((dependency) -> !dependency.getTargetClass().getName().startsWith("org.springframework.data."))
				.findFirst()
				.ifPresent((dependency) -> findings.add(toCheck(LOW, project.at(type), "« " + type.getSimpleName()
						+ " » utilise " + dependency.getTargetClass().getSimpleName() + " de Spring. Contient-elle une règle métier ?")));
		}
		return Rule.Outcome.of(findings);
	}

	private static Rule.Outcome modelInController(Project project) {
		if (project.modelCallers().isEmpty()) {
			return notApplicable("Aucun appel à un modèle d'IA.");
		}
		return Rule.Outcome.of(project.endpoints().stream().map(Project.Endpoint::method)
			.filter((method) -> Project.accesses(method).stream().anyMatch(Project::isModelCall))
			.map((method) -> problem(MEDIUM, project.at(method), "« " + method.getName() + " » appelle le modèle depuis le contrôleur."))
			.distinct().toList());
	}

	private static Rule.Outcome transaction(Project project) {
		if (project.modelCallers().isEmpty()) {
			return notApplicable("Aucun appel à un modèle d'IA.");
		}
		List<Finding> findings = new ArrayList<>();
		for (JavaCodeUnit unit : project.modelCallers()) {
			if (!(unit instanceof JavaMethod method)
					|| !Project.annotated(method, "Transactional") && !Project.annotated(method.getOwner(), "Transactional")) {
				continue;
			}
			if (Stream.concat(method.getAnnotations().stream(), method.getOwner().getAnnotations().stream())
				.filter((annotation) -> annotation.getRawType().getSimpleName().equals("Transactional")).findFirst()
				.filter((annotation) -> Project.values(annotation, "propagation", "value").stream()
					.anyMatch(Set.of("NOT_SUPPORTED", "NEVER")::contains)).isPresent()) {
				continue;
			}
			String message = "« " + method.getName() + " » appelle le modèle pendant une transaction.";
			findings.add(Project.accesses(method).stream().anyMatch(Project::isModelCall)
					? problem(HIGH, project.at(method), message)
					: toCheck(HIGH, project.at(method), message + " L'appel passe par une autre méthode."));
		}
		return Rule.Outcome.of(findings);
	}

	private static Rule.Outcome repositoryInController(Project project) {
		if (project.endpoints().isEmpty() || project.classes().stream().noneMatch(project::isRepository)) {
			return notApplicable("Le projet n'a pas à la fois des contrôleurs et des dépôts Spring Data.");
		}
		return Rule.Outcome.of(project.endpoints().stream().map((endpoint) -> endpoint.method().getOwner()).distinct()
			.filter((type) -> type.getDirectDependenciesFromSelf().stream().map(Dependency::getTargetClass).anyMatch(project::isRepository))
			.map((type) -> problem(LOW, project.at(type), "« " + type.getSimpleName() + " » utilise directement la base de données."))
			.toList());
	}

	private static Rule.Outcome entityInApi(Project project) {
		if (project.endpoints().isEmpty() || project.classes().stream().noneMatch(QualityRules::isEntity)) {
			return notApplicable("Le projet n'a pas à la fois des points d'accès web et des entités.");
		}
		Set<Finding> findings = new LinkedHashSet<>();
		for (Project.Endpoint endpoint : project.endpoints()) {
			JavaMethod method = endpoint.method();
			if (Project.annotated(method.getOwner(), "RestController") || Project.annotated(method, "ResponseBody")) {
				method.getReturnType().getAllInvolvedRawTypes().stream().filter(QualityRules::isEntity)
					.forEach((type) -> findings.add(problem(MEDIUM, project.at(method),
							"« " + method.getName() + " » renvoie l'entité " + type.getSimpleName() + ".")));
			}
			method.getParameters().stream().filter((parameter) -> endpoint.parameterAnnotated(parameter.getIndex(), "RequestBody"))
				.flatMap((parameter) -> parameter.getType().getAllInvolvedRawTypes().stream()).filter(QualityRules::isEntity)
				.forEach((type) -> findings.add(problem(MEDIUM, project.at(method),
						"« " + method.getName() + " » reçoit l'entité " + type.getSimpleName() + " : un client peut remplir tous ses champs.")));
		}
		return Rule.Outcome.of(List.copyOf(findings));
	}

	private static boolean isEntity(JavaClass type) {
		return Project.annotated(type, "Entity", "Document") && type.getAnnotations().stream()
			.anyMatch((annotation) -> annotation.getRawType().getName().matches("(jakarta|javax)\\.persistence\\.Entity|org\\.springframework\\.data\\..*Document"));
	}

	private static Rule.Outcome validation(Project project) {
		Set<Finding> findings = new LinkedHashSet<>();
		boolean bodies = false;
		for (Project.Endpoint endpoint : project.endpoints()) {
			for (JavaParameter parameter : endpoint.method().getParameters()) {
				JavaClass type = parameter.getRawType();
				if (!endpoint.parameterAnnotated(parameter.getIndex(), "RequestBody") || !project.isProjectClass(type) || type.isEnum()) {
					continue;
				}
				bodies = true;
				if (!endpoint.parameterAnnotated(parameter.getIndex(), "Valid", "Validated")) {
					findings.add(problem(MEDIUM, project.at(endpoint.method()),
							"« " + endpoint.method().getName() + " » reçoit « " + type.getSimpleName() + " » sans @Valid."));
				}
			}
		}
		return bodies ? Rule.Outcome.of(List.copyOf(findings)) : notApplicable("Aucun objet du projet n'est reçu avec @RequestBody.");
	}

	private static Rule.Outcome queries(Project project) {
		if (project.classes().stream().noneMatch(project::isRepository)) {
			return notApplicable("Aucun dépôt Spring Data.");
		}
		List<Finding> findings = new ArrayList<>();
		project.classes().stream().flatMap((type) -> type.getMethodCallsFromSelf().stream())
			.filter((call) -> call.getTarget().getName().equals("findAll") && call.getTarget().getRawParameterTypes().isEmpty()
					&& project.isRepository(call.getTargetOwner()))
			.forEach((call) -> findings.add(toCheck(MEDIUM, project.at(call), "findAll() lit toute la table. Combien de lignes peut-elle contenir ?")));
		for (Sources.Unit unit : project.sources().units()) {
			unit.tree().findAll(MethodCallExpr.class, (call) -> call.getScope().map(Node::toString).orElse("")
				.matches("(?i)(this\\.)?\\w*(repository|repo|dao)") && inLoop(call))
				.forEach((call) -> findings.add(toCheck(MEDIUM, unit.at(call), "Cette requête semble faite dans une boucle, une fois par élément.")));
		}
		return Rule.Outcome.of(findings);
	}

	/** Remonte jusqu'à la méthode. La liste parcourue par un for n'est lue qu'une fois : elle ne compte pas. */
	private static boolean inLoop(Node node) {
		Node child = node;
		Node parent = node.getParentNode().orElse(null);
		while (parent != null && !(parent instanceof MethodDeclaration) && !(parent instanceof TypeDeclaration<?>)) {
			if (parent instanceof ForEachStmt loop && loop.getBody() == child || parent instanceof ForStmt forLoop && forLoop.getBody() == child
					|| parent instanceof WhileStmt || parent instanceof DoStmt) {
				return true;
			}
			if (parent instanceof LambdaExpr lambda && lambda.getParentNode().filter((call) -> call instanceof MethodCallExpr iteration
					&& (iteration.getNameAsString().equals("forEach") || iteration.toString().contains(".stream()")
							&& Set.of("map", "flatMap", "filter", "peek", "mapToObj").contains(iteration.getNameAsString()))).isPresent()) {
				return true;
			}
			child = parent;
			parent = parent.getParentNode().orElse(null);
		}
		return false;
	}

	private static Rule.Outcome migrations(Project project) {
		if (!project.hasArtifact("data-jpa", "hibernate-core")) {
			return notApplicable("JPA n'est pas utilisé.");
		}
		List<Finding> findings = new ArrayList<>();
		for (Settings.Entry entry : project.settings().named("spring.jpa.hibernate.ddl-auto", "spring.jpa.properties.hibernate.hbm2ddl.auto")) {
			String value = entry.knownValue();
			if (value != null && !entry.local() && Set.of("update", "create", "create-drop", "create-only", "drop").contains(value.toLowerCase(Locale.ROOT))) {
				findings.add(problem(HIGH, entry.place(), "Hibernate modifie la base au démarrage (" + value + ")."));
			}
		}
		if (!project.hasArtifact("flyway", "liquibase")) {
			findings.add(toCheck(MEDIUM, Finding.Place.PROJECT, "Ni Flyway ni Liquibase : comment les changements de tables sont-ils suivis ?"));
		}
		return Rule.Outcome.of(findings);
	}

	private static Rule.Outcome timeouts(Project project) {
		if (project.modelCallers().isEmpty()) {
			return notApplicable("Aucun appel à un modèle d'IA.");
		}
		boolean set = project.settings().all().stream()
			.anyMatch((entry) -> (entry.key().startsWith("spring.ai.") && !entry.key().startsWith("spring.ai.mcp.") || entry.key().startsWith("spring.http."))
					&& entry.key().endsWith("timeout"))
				|| callsNamed(project, "(?i)(set)?(connect|read|request|response)?timeout(Duration)?|withTimeout|orTimeout|timeLimiter");
		return Rule.Outcome.of(set ? List.of()
				: List.of(toCheck(MEDIUM, Finding.Place.PROJECT, "Aucune durée maximale n'est visible pour les appels à l'IA.")));
	}

	private static Rule.Outcome tokens(Project project) {
		if (project.modelCallers().isEmpty()) {
			return notApplicable("Aucun appel à un modèle d'IA.");
		}
		boolean set = project.settings().under("spring.ai.").stream()
			.anyMatch((entry) -> entry.key().matches(".*\\.(max(completion|output)?tokens|numpredict)"))
				|| callsNamed(project, "max(Completion|Output)?Tokens|numPredict");
		return Rule.Outcome.of(set ? List.of()
				: List.of(toCheck(MEDIUM, Finding.Place.PROJECT, "Aucun nombre maximal de jetons n'est visible pour les réponses de l'IA.")));
	}

	private static boolean callsNamed(Project project, String regex) {
		return project.classes().stream().flatMap((type) -> type.getMethodCallsFromSelf().stream())
			.anyMatch((call) -> !project.isProjectClass(call.getTargetOwner()) && call.getTarget().getName().matches(regex));
	}

	private static Rule.Outcome errors(Project project) {
		if (project.endpoints().isEmpty()) {
			return notApplicable("Aucun point d'accès web.");
		}
		List<Finding> findings = new ArrayList<>();
		for (String prefix : List.of("server.error.", "spring.web.error.")) {
			for (String name : List.of("include-stacktrace", "include-message", "include-binding-errors", "include-exception")) {
				project.settings().named(prefix + name).stream()
					.filter((entry) -> !entry.local() && (entry.is("always") || entry.is("true")))
					.forEach((entry) -> findings.add(name.equals("include-stacktrace")
							? problem(HIGH, entry.place(), "Le détail technique des erreurs est envoyé aux clients.")
							: toCheck(LOW, entry.place(), "« " + entry.name() + " » envoie des détails internes aux clients.")));
			}
		}
		boolean rest = project.endpoints().stream().anyMatch((endpoint) -> Project.annotated(endpoint.method().getOwner(), "RestController"));
		boolean handled = project.classes().stream().anyMatch((type) -> Project.annotated(type, "RestControllerAdvice", "ControllerAdvice"))
				|| project.settings().named("spring.mvc.problemdetails.enabled", "spring.webflux.problemdetails.enabled").stream()
					.anyMatch((entry) -> entry.is("true"));
		if (rest && !handled) {
			findings.add(toCheck(LOW, Finding.Place.PROJECT, "Aucun format d'erreur commun n'est visible dans ce module."));
		}
		return Rule.Outcome.of(findings);
	}

	private static Rule.Outcome settings(Project project) {
		List<JavaClass> types = project.classes().stream().filter((type) -> Project.annotated(type, "ConfigurationProperties")).toList();
		if (types.isEmpty()) {
			return notApplicable("Aucune classe @ConfigurationProperties.");
		}
		return Rule.Outcome.of(types.stream().filter((type) -> !Project.annotated(type, "Validated"))
			.map((type) -> problem(LOW, project.at(type), "« " + type.getSimpleName() + " » n'est pas vérifiée au démarrage."))
			.toList());
	}

	private static Rule.Outcome health(Project project) {
		if (project.modelCallers().isEmpty()) {
			return notApplicable("Aucun appel à un modèle d'IA.");
		}
		return Rule.Outcome.of(project.modelCallers().stream().filter(JavaMethod.class::isInstance).map(JavaMethod.class::cast)
			.filter((method) -> Set.of("health", "doHealthCheck").contains(method.getName()))
			.map((method) -> problem(MEDIUM, project.at(method), "Ce contrôle de santé appelle le modèle."))
			.toList());
	}

	private static Rule.Outcome tests(Project project) {
		List<Finding> findings = new ArrayList<>();
		boolean tests = project.tests().stream().flatMap((type) -> type.getMethods().stream())
			.anyMatch((method) -> Project.annotated(method, "Test", "ParameterizedTest", "RepeatedTest", "TestFactory", "ArchTest", "Property"));
		if (!tests) {
			findings.add(problem(MEDIUM, Finding.Place.PROJECT, "Aucun test trouvé dans ce module."));
			return Rule.Outcome.of(findings);
		}
		if (project.hasArtifact("spring-security", "starter-security") && !(project.endpoints().isEmpty() && project.aiTools().isEmpty())) {
			boolean roles = project.tests().stream().flatMap((type) -> type.getDirectDependenciesFromSelf().stream())
				.map((dependency) -> dependency.getTargetClass().getName())
				.anyMatch((name) -> name.startsWith("org.springframework.security."))
					|| project.tests().stream().flatMap((type) -> type.getMethodCallsFromSelf().stream())
						.anyMatch((call) -> Set.of("withBasicAuth", "basicAuthentication", "setBasicAuth", "setBearerAuth").contains(call.getTarget().getName()));
			if (!roles) {
				findings.add(toCheck(MEDIUM, Finding.Place.PROJECT, "Aucun test ne semble se connecter avec un rôle."));
			}
		}
		if (project.hasTestArtifact(":h2") && project.hasArtifact(":postgresql", ":mysql-connector", ":mariadb-java-client", ":ojdbc", ":mssql-jdbc")
				&& !project.hasTestArtifact("testcontainers")) {
			findings.add(toCheck(LOW, Finding.Place.PROJECT, "Les tests semblent utiliser H2, et non la même base que la production."));
		}
		return Rule.Outcome.of(findings);
	}

	private static Rule.Outcome docker(Project project) {
		Path file = project.directory().resolve("Dockerfile");
		if (!Files.isRegularFile(file)) {
			return notApplicable("Aucun Dockerfile à la racine du module.");
		}
		List<String> lines;
		try {
			lines = new String(Files.readAllBytes(file), StandardCharsets.UTF_8).lines().map(String::strip).toList();
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
		List<Finding> findings = new ArrayList<>();
		Set<String> stages = new LinkedHashSet<>();
		String user = null;
		int last = 0;
		for (int i = 0; i < lines.size(); i++) {
			String line = lines.get(i);
			Finding.Place place = new Finding.Place("Dockerfile", i + 1);
			Matcher from = DOCKER_FROM.matcher(line);
			if (from.matches()) {
				String image = from.group(1);
				user = null;
				last = i + 1;
				boolean versioned = image.substring(image.lastIndexOf('/') + 1).matches(".+[:@].+") && !image.endsWith(":latest");
				if (!versioned && !stages.contains(image) && !image.contains("$") && !image.equals("scratch")) {
					findings.add(problem(MEDIUM, place, "L'image « " + image + " » n'a pas de version fixe."));
				}
				if (from.group(2) != null) {
					stages.add(from.group(2));
				}
			}
			else if (line.matches("(?i)USER\\s+.+")) {
				user = line.substring(4).strip();
			}
			else if (line.matches("(?i)(ENV|ARG)\\s+\\w*(PASSWORD|SECRET|API_?KEY|TOKEN)\\w*[=\\s]\\s*[^$\\s].*")) {
				findings.add(problem(HIGH, place, "Un secret semble écrit dans l'image."));
			}
		}
		if (user == null || user.matches("(?i)(root|0)(:.*)?")) {
			findings.add(toCheck(MEDIUM, new Finding.Place("Dockerfile", last),
					"L'application semble tourner avec un compte administrateur. L'image de départ définit-elle un autre compte ?"));
		}
		return Rule.Outcome.of(findings);
	}

}
