package io.aishield.report;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

import javax.tools.ToolProvider;

import io.aishield.report.Report.Result;
import io.aishield.report.Report.Status;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

class ReportTests {

	private static final Set<String> COMMON = Set.of("org.springframework.boot:spring-boot-starter-webmvc",
			"org.springframework.boot:spring-boot-starter-security", "org.springframework.ai:spring-ai-client-chat",
			"org.springframework.boot:spring-boot-starter-data-jpa", "org.springframework.boot:spring-boot-starter-actuator");

	@TempDir
	Path target;

	@Test
	void everyRuleFindsItsProblemInTheFragileProject() throws IOException {
		Report report = report("fragile", Set.of("io.aishield:ai-shield-spring-boot-starter"), Set.of());
		assertThat(report.results()).allSatisfy((result) -> assertThat(result.status()).as(result.id() + " " + result.note())
			// AI Shield y limite déjà le débit ; l'autre projet couvre ce cas.
			.isIn(result.id().equals("SEC-10") ? Set.of(Status.OK) : Set.of(Status.PROBLEM, Status.TO_CHECK)));
	}

	@Test
	void findingsPointToTheRightLine() throws IOException {
		Report report = report("fragile", Set.of(), Set.of());
		assertThat(locations(report, "SEC-01")).contains("src/main/java/shop/ShopApplication.java:25");
		assertThat(locations(report, "SEC-09")).containsExactly("src/main/java/shop/web/AssistantController.java:63");
		assertThat(locations(report, "QUA-04")).containsExactly("src/main/java/shop/orders/OrderService.java:25");
		assertThat(locations(report, "QUA-09")).as("le profil dev ne compte pas")
			.containsExactly("src/main/resources/application.yml:6", "Projet");
		assertThat(result(report, "SEC-10").status()).isEqualTo(Status.TO_CHECK);
	}

	@Test
	void endpointDeclaredOnAnInterfaceIsChecked() throws IOException {
		Report report = report("fragile", Set.of(), Set.of());
		assertThat(result(report, "QUA-07").findings()).extracting(Finding::message)
			.contains("« pay » reçoit « Payment » sans @Valid.");
	}

	@Test
	void solidProjectHasNoFinding() throws IOException {
		Report report = report("solid", Set.of("org.flywaydb:flyway-core", "com.bucket4j:bucket4j-spring-boot-starter"), Set.of());
		// Ce projet d'exemple n'a pas de tests : c'est le seul point attendu.
		assertThat(report.findings()).extracting(Finding::message).containsExactly("Aucun test trouvé dans ce module.");
		assertThat(report.count(Status.NOT_RUN)).isZero();
	}

	@Test
	void secretsNeverAppearInTheReport() throws IOException {
		String html = HtmlWriter.write(report("fragile", Set.of(), Set.of()));
		assertThat(html).contains("spring.datasource.password").doesNotContain("motdepasse-tres-secret", "sk-abcdef");
	}

	@Test
	void ignoredRuleStaysVisible() throws IOException {
		Report report = report("fragile", Set.of(), Set.of("SEC-12"));
		assertThat(result(report, "SEC-12").status()).isEqualTo(Status.IGNORED);
		assertThat(HtmlWriter.write(report)).contains("ignoredRules").contains("Ce que ce rapport ne contrôle pas");
	}

	@Test
	void onlyCertainProblemsCanStopTheBuild() throws IOException {
		Report report = report("solid", Set.of(), Set.of());
		assertThat(report.count(false)).isPositive();
		assertThat(report.blocking(Severity.HIGH)).isZero();
		assertThat(report.blocking(Severity.MEDIUM)).isEqualTo(1);
	}

	@Test
	void unreadableFilesAreReported() throws IOException {
		Path resources = Files.createDirectories(this.target.resolve("broken"));
		Files.writeString(resources.resolve("application.yml"), "a: [1\nb: }");
		Settings settings = Settings.load(List.of(resources), (file) -> file.getFileName().toString());
		assertThat(settings.unreadable()).containsExactly("application.yml");
	}

	@Test
	void pathPatterns() {
		assertThat(SecurityRules.matches("/ai/**", "/ai/ask")).isTrue();
		assertThat(SecurityRules.matches("/ai/**", "/ai")).isTrue();
		assertThat(SecurityRules.matches("/ai/*", "/ai/a/b")).isFalse();
		assertThat(SecurityRules.matches("/ai/{id}/x", "/ai/3/x")).isTrue();
		assertThat(SecurityRules.matches("/", "/ai")).isFalse();
	}

	@Test
	void ruleIdentifiersAreUnique() {
		List<String> ids = Stream.of(SecurityRules.ALL, QualityRules.ALL).flatMap(List::stream).map(Rule::id).toList();
		assertThat(new TreeSet<>(ids)).hasSameSizeAs(ids);
	}

	private Report report(String name, Set<String> artifacts, Set<String> ignored) throws IOException {
		Path directory = Path.of("src/test/projects", name);
		Path classes = Files.createDirectories(this.target.resolve(name));
		try (Stream<Path> files = Files.walk(directory)) {
			Stream<String> options = Stream.of("-parameters", "-proc:none", "-d", classes.toString(), "-cp",
					System.getProperty("java.class.path"));
			String[] arguments = Stream.concat(options, files.map(Path::toString).filter((file) -> file.endsWith(".java"))).toArray(String[]::new);
			assertThat(ToolProvider.getSystemJavaCompiler().run(null, null, null, arguments)).isZero();
		}
		Set<String> all = new TreeSet<>(COMMON);
		all.addAll(artifacts);
		Project project = Project.load(new Project.Layout(directory, List.of(directory.resolve("src/main/java")),
				List.of(directory.resolve("src/main/resources")), classes, this.target.resolve("no-tests"), all, Set.of()));
		return Report.create(name, "1", project, ignored);
	}

	private static Result result(Report report, String id) {
		return report.results().stream().filter((result) -> result.id().equals(id)).findFirst().orElseThrow();
	}

	private static List<String> locations(Report report, String id) {
		return result(report, id).findings().stream().map(Finding::location).toList();
	}

}
