package io.aishield.report;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Stream;

import com.tngtech.archunit.ArchConfiguration;
import com.tngtech.archunit.core.domain.JavaAccess;
import com.tngtech.archunit.core.domain.JavaAnnotation;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaCodeUnit;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.domain.properties.CanBeAnnotated;
import com.tngtech.archunit.core.importer.ClassFileImporter;

/** Tout ce que les règles peuvent lire du projet : code compilé, sources, réglages et dépendances. */
final class Project {

	/** Dossiers et dépendances donnés par Maven. {@code testArtifacts} ne sert qu'aux tests. */
	record Layout(Path directory, List<Path> sources, List<Path> resources, Path classes, Path testClasses,
			Set<String> artifacts, Set<String> testArtifacts) {
	}

	/**
	 * Un point d'accès web. Ses annotations peuvent être sur l'interface qu'il implémente, comme avec OpenAPI :
	 * {@code declarations} contient la méthode et celles qu'elle remplace.
	 */
	record Endpoint(JavaMethod method, List<JavaMethod> declarations, Set<String> paths, Set<String> verbs,
			Set<String> produces) {

		boolean parameterAnnotated(int index, String... simpleNames) {
			return this.declarations.stream().anyMatch((method) -> annotated(method.getParameters().get(index), simpleNames));
		}

	}

	private static final Map<String, String> MAPPINGS = Map.of("GetMapping", "GET", "PostMapping", "POST",
			"PutMapping", "PUT", "PatchMapping", "PATCH", "DeleteMapping", "DELETE", "RequestMapping", "");

	private static final String WEB = "org.springframework.web.bind.annotation.";

	private final Layout layout;

	private final JavaClasses classes;

	private final JavaClasses tests;

	private final Sources sources;

	private final Settings settings;

	/** Méthode du projet vers les méthodes du projet qui l'appellent. */
	private final Map<JavaCodeUnit, Set<JavaCodeUnit>> callers = new HashMap<>();

	private final Set<JavaCodeUnit> modelCallers;

	private final List<Endpoint> endpoints = new ArrayList<>();

	private Project(Layout layout) throws IOException {
		this.layout = layout;
		// Sans cela, ArchUnit chercherait les classes de Spring dans le plugin au lieu du projet.
		ArchConfiguration.get().setResolveMissingDependenciesFromClassPath(false);
		this.classes = importClasses(layout.classes());
		this.tests = importClasses(layout.testClasses());
		this.sources = Sources.load(layout.sources(), this::name);
		this.settings = Settings.load(layout.resources(), this::name);
		indexCallers();
		this.modelCallers = reaching(Project::isModelCall);
		indexEndpoints();
	}

	static Project load(Layout layout) throws IOException {
		return new Project(layout);
	}

	private static JavaClasses importClasses(Path directory) {
		ClassFileImporter importer = new ClassFileImporter();
		return Files.isDirectory(directory) ? importer.importPath(directory) : importer.importClasses(List.of());
	}

	String name(Path file) {
		Path absolute = file.toAbsolutePath().normalize();
		Path base = this.layout.directory().toAbsolutePath().normalize();
		return (absolute.startsWith(base) ? base.relativize(absolute) : absolute).toString().replace('\\', '/');
	}

	Path directory() {
		return this.layout.directory();
	}

	JavaClasses classes() {
		return this.classes;
	}

	JavaClasses tests() {
		return this.tests;
	}

	Sources sources() {
		return this.sources;
	}

	Settings settings() {
		return this.settings;
	}

	List<Endpoint> endpoints() {
		return this.endpoints;
	}

	List<Endpoint> aiEndpoints() {
		return this.endpoints.stream().filter((endpoint) -> this.modelCallers.contains(endpoint.method())).toList();
	}

	/** Méthodes qui appellent un modèle, directement ou par d'autres méthodes du projet. */
	Set<JavaCodeUnit> modelCallers() {
		return this.modelCallers;
	}

	List<JavaMethod> methods() {
		return this.classes.stream().flatMap((type) -> type.getMethods().stream()).toList();
	}

	List<JavaMethod> aiTools() {
		return methods().stream().filter((method) -> aiTool(method) != null).toList();
	}

	/** Annotation qui fait de la méthode un outil d'IA, ou null. */
	static JavaAnnotation<?> aiTool(JavaMethod method) {
		return method.getAnnotations().stream().filter((annotation) -> {
			String name = annotation.getRawType().getName();
			return name.equals("org.springframework.ai.tool.annotation.Tool")
					|| name.equals("dev.langchain4j.agent.tool.Tool") || name.endsWith(".McpTool");
		}).findFirst().orElse(null);
	}

	boolean hasArtifact(String... parts) {
		return this.layout.artifacts().stream().anyMatch((name) -> Arrays.stream(parts).anyMatch(name::contains));
	}

	boolean hasTestArtifact(String... parts) {
		return hasArtifact(parts) || this.layout.testArtifacts().stream().anyMatch((name) -> Arrays.stream(parts).anyMatch(name::contains));
	}

	boolean usesSpring() {
		return hasArtifact("spring-boot", "spring-context");
	}

	boolean usesAi() {
		return !this.modelCallers.isEmpty() || !aiTools().isEmpty()
				|| hasArtifact("spring-ai-", "langchain4j", "openai-java", "anthropic-java");
	}

	boolean usesShield() {
		return hasArtifact("ai-shield-spring-boot-starter");
	}

	boolean uses(String typeName) {
		return this.classes.stream().anyMatch((type) -> uses(type, typeName));
	}

	static boolean uses(JavaClass type, String typeName) {
		return type.getDirectDependenciesFromSelf()
			.stream()
			.anyMatch((dependency) -> dependency.getTargetClass().getBaseComponentType().getName().equals(typeName));
	}

	Finding.Place at(JavaClass type) {
		return this.sources.find(type.getName(), null, 0);
	}

	Finding.Place at(JavaMethod method) {
		return this.sources.find(method.getOwner().getName(), method.getName(), method.getRawParameterTypes().size());
	}

	Finding.Place at(JavaAccess<?> access) {
		return new Finding.Place(at(access.getOriginOwner()).file(), access.getLineNumber());
	}

	/** Accès faits par une méthode : appels et références du type {@code Classe::methode}. */
	static Collection<JavaAccess<?>> accesses(JavaCodeUnit unit) {
		List<JavaAccess<?>> result = new ArrayList<>(unit.getCallsFromSelf());
		result.addAll(unit.getMethodReferencesFromSelf());
		return result;
	}

	/** Méthodes qui font un tel accès, directement ou en passant par d'autres méthodes du projet. */
	Set<JavaCodeUnit> reaching(Predicate<JavaAccess<?>> wanted) {
		Set<JavaCodeUnit> found = new LinkedHashSet<>();
		Deque<JavaCodeUnit> queue = new ArrayDeque<>();
		this.classes.stream()
			.flatMap((type) -> type.getCodeUnits().stream())
			.filter((unit) -> accesses(unit).stream().anyMatch(wanted))
			.forEach(queue::add);
		while (!queue.isEmpty()) {
			JavaCodeUnit unit = queue.poll();
			if (found.add(unit)) {
				queue.addAll(this.callers.getOrDefault(unit, Set.of()));
			}
		}
		return found;
	}

	static boolean isModelCall(JavaAccess<?> access) {
		String owner = access.getTargetOwner().getName();
		String name = access.getTarget().getName();
		if (owner.startsWith("org.springframework.ai.chat.client.ChatClient")) {
			return name.equals("call") || name.equals("stream");
		}
		if (owner.startsWith("org.springframework.ai.") && owner.endsWith("Model")) {
			return Set.of("call", "stream", "embed", "embedForResponse").contains(name);
		}
		if (owner.startsWith("dev.langchain4j.model.")) {
			return Set.of("chat", "generate", "embed", "embedAll").contains(name);
		}
		if (owner.startsWith("com.openai.") || owner.startsWith("com.anthropic.")) {
			return name.startsWith("create");
		}
		// Interface LangChain4j : la bibliothèque écrit le code qui appelle le modèle.
		return access.getTargetOwner().isInterface() && (annotated(access.getTargetOwner(), "AiService")
				|| access.getTargetOwner().getMethods().stream().filter((method) -> method.getName().equals(name))
					.anyMatch((method) -> method.getAnnotations().stream()
						.anyMatch((a) -> a.getRawType().getName().startsWith("dev.langchain4j.service."))));
	}

	/** Compare le nom court, pour accepter les versions {@code javax} et {@code jakarta}. */
	static boolean annotated(CanBeAnnotated element, String... simpleNames) {
		Collection<? extends JavaAnnotation<?>> annotations = (element instanceof JavaClass type) ? type.getAnnotations()
				: (element instanceof com.tngtech.archunit.core.domain.JavaMember member) ? member.getAnnotations()
						: ((com.tngtech.archunit.core.domain.JavaParameter) element).getAnnotations();
		return annotations.stream()
			.anyMatch((annotation) -> Arrays.asList(simpleNames).contains(annotation.getRawType().getSimpleName()));
	}

	/** Valeurs d'un attribut d'annotation, qu'il contienne un texte seul ou une liste. */
	static Set<String> values(JavaAnnotation<?> annotation, String... attributes) {
		Set<String> result = new LinkedHashSet<>();
		for (String attribute : attributes) {
			Object value = annotation.get(attribute).orElse(null);
			if (value instanceof Object[] array) {
				Arrays.stream(array).map(Project::text).forEach(result::add);
			}
			else if (value != null && !value.toString().isEmpty()) {
				result.add(text(value));
			}
		}
		return result;
	}

	private static String text(Object value) {
		return (value instanceof com.tngtech.archunit.core.domain.JavaEnumConstant constant) ? constant.name()
				: value.toString();
	}

	boolean isProjectClass(JavaClass type) {
		return this.classes.contain(type.getName());
	}

	/** Dépôt Spring Data du projet : interface qui étend un type de {@code org.springframework.data}. */
	boolean isRepository(JavaClass type) {
		return type.getName().startsWith("org.springframework.data.") && type.getSimpleName().endsWith("Repository")
				|| type.isInterface() && type.getAllRawInterfaces()
					.stream()
					.anyMatch((parent) -> parent.getName().startsWith("org.springframework.data."));
	}

	private void indexCallers() {
		for (JavaClass type : this.classes) {
			for (JavaCodeUnit unit : type.getCodeUnits()) {
				for (JavaAccess<?> access : accesses(unit)) {
					for (JavaCodeUnit target : targets(access)) {
						this.callers.computeIfAbsent(target, (key) -> new LinkedHashSet<>()).add(unit);
					}
				}
			}
		}
	}

	/** Méthodes du projet qui peuvent répondre à cet appel, y compris les implémentations d'une interface. */
	private List<JavaCodeUnit> targets(JavaAccess<?> access) {
		if (!isProjectClass(access.getTargetOwner())
				|| !(access.getTarget() instanceof com.tngtech.archunit.core.domain.AccessTarget.CodeUnitAccessTarget target)) {
			return List.of();
		}
		List<JavaCodeUnit> result = new ArrayList<>();
		target.resolveMember().ifPresent(result::add);
		List<String> parameters = target.getRawParameterTypes().stream().map(JavaClass::getName).toList();
		for (JavaClass subclass : access.getTargetOwner().getAllSubclasses()) {
			subclass.getMethods()
				.stream()
				.filter((method) -> method.getName().equals(target.getName())
						&& method.getRawParameterTypes().stream().map(JavaClass::getName).toList().equals(parameters))
				.forEach(result::add);
		}
		return result;
	}

	private void indexEndpoints() {
		for (JavaClass type : this.classes) {
			if (!annotated(type, "RestController", "Controller")) {
				continue;
			}
			Set<String> prefixes = new LinkedHashSet<>();
			Stream.concat(Stream.of(type), type.getAllRawInterfaces().stream())
				.flatMap((declared) -> declared.getAnnotations().stream())
				.filter((annotation) -> annotation.getRawType().getName().equals(WEB + "RequestMapping"))
				.forEach((annotation) -> prefixes.addAll(values(annotation, "value", "path")));
			for (JavaMethod method : type.getMethods()) {
				List<JavaMethod> declarations = declarations(method);
				for (JavaAnnotation<JavaMethod> annotation : declarations.stream().flatMap((declared) -> declared.getAnnotations().stream()).toList()) {
					String verb = MAPPINGS.get(annotation.getRawType().getSimpleName());
					if (verb != null && annotation.getRawType().getName().startsWith(WEB)) {
						Set<String> verbs = verb.isEmpty() ? values(annotation, "method") : Set.of(verb);
						this.endpoints.add(new Endpoint(method, declarations, join(prefixes, values(annotation, "value", "path")),
								verbs, values(annotation, "produces")));
					}
				}
			}
		}
	}

	private static List<JavaMethod> declarations(JavaMethod method) {
		List<JavaMethod> result = new ArrayList<>(List.of(method));
		for (JavaClass parent : method.getOwner().getAllRawInterfaces()) {
			parent.getMethods().stream()
				.filter((other) -> other.getName().equals(method.getName())
						&& other.getRawParameterTypes().equals(method.getRawParameterTypes()))
				.forEach(result::add);
		}
		return result;
	}

	private static Set<String> join(Set<String> prefixes, Set<String> paths) {
		Set<String> result = new LinkedHashSet<>();
		for (String prefix : prefixes.isEmpty() ? Set.of("") : prefixes) {
			for (String path : paths.isEmpty() ? Set.of("") : paths) {
				String full = ("/" + prefix + "/" + path).replaceAll("/+", "/");
				result.add((full.length() > 1 && full.endsWith("/")) ? full.substring(0, full.length() - 1) : full);
			}
		}
		return result;
	}

}
