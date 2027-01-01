package io.aishield.report;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.plugins.annotations.ResolutionScope;
import org.apache.maven.project.MavenProject;

/**
 * Contrôle le projet et écrit {@code target/ai-shield/rapport.html} et {@code rapport.json}.
 * Placé juste avant les tests, pour que le rapport existe même si un test échoue.
 */
@Mojo(name = "rapport", defaultPhase = LifecyclePhase.PROCESS_TEST_CLASSES, threadSafe = true,
		requiresDependencyResolution = ResolutionScope.TEST)
public class ReportMojo extends AbstractMojo {

	public enum FailOn { NEVER, HIGH, MEDIUM, LOW }

	@Parameter(defaultValue = "${project}", readonly = true, required = true)
	private MavenProject project;

	@Parameter(property = "ai-shield.report.directory", defaultValue = "${project.build.directory}/ai-shield")
	private File reportDirectory;

	/** Arrête le build à partir de cette gravité. Les points « à vérifier » ne l'arrêtent jamais. */
	@Parameter(property = "ai-shield.report.failOn", defaultValue = "NEVER")
	private FailOn failOn;

	/** Règles à ne pas lancer, par exemple QUA-05. Elles restent affichées comme ignorées. */
	@Parameter(property = "ai-shield.report.ignoredRules")
	private Set<String> ignoredRules = Set.of();

	@Parameter(property = "ai-shield.report.skip", defaultValue = "false")
	private boolean skip;

	@Override
	public void execute() throws MojoExecutionException, MojoFailureException {
		if (this.skip || "pom".equals(this.project.getPackaging())) {
			getLog().debug("AI Shield : pas de rapport pour ce module.");
			return;
		}
		Report report;
		Path html = this.reportDirectory.toPath().resolve("rapport.html");
		try {
			Project content = Project.load(layout());
			if (!content.usesSpring()) {
				getLog().info("AI Shield : ce module n'utilise pas Spring, pas de rapport.");
				return;
			}
			if (content.classes().isEmpty()) {
				getLog().warn("AI Shield : aucune classe compilée, pas de rapport. Lancez par exemple « mvn package ».");
				return;
			}
			report = Report.create(this.project.getName(), this.project.getVersion(), content, this.ignoredRules);
			Files.createDirectories(html.getParent());
			Files.writeString(html, HtmlWriter.write(report));
			Files.writeString(html.resolveSibling("rapport.json"), new ObjectMapper()
				.enable(SerializationFeature.INDENT_OUTPUT).writeValueAsString(report));
		}
		catch (IOException ex) {
			throw new MojoExecutionException("AI Shield : le rapport n'a pas pu être écrit", ex);
		}
		String message = "AI Shield : " + report.summary() + ". Rapport : " + html.toUri();
		if (report.findings().isEmpty()) {
			getLog().info(message);
		}
		else {
			getLog().warn(message);
		}
		if (this.failOn != FailOn.NEVER) {
			long blocking = report.blocking(Severity.valueOf(this.failOn.name()));
			if (blocking > 0) {
				throw new MojoFailureException("AI Shield : " + blocking + " problème(s) à corriger (failOn=" + this.failOn + "). Rapport : " + html.toUri());
			}
		}
	}

	private Project.Layout layout() {
		Path target = Path.of(this.project.getBuild().getDirectory());
		// Le code généré n'est pas écrit par l'équipe : ses sources ne sont pas relues.
		List<Path> sources = this.project.getCompileSourceRoots().stream().map(Path::of).filter((path) -> !path.startsWith(target)).toList();
		return new Project.Layout(this.project.getBasedir().toPath(), sources,
				this.project.getResources().stream().map((resource) -> Path.of(resource.getDirectory())).distinct().toList(),
				Path.of(this.project.getBuild().getOutputDirectory()), Path.of(this.project.getBuild().getTestOutputDirectory()),
				artifacts(false), artifacts(true));
	}

	private Set<String> artifacts(boolean test) {
		return this.project.getArtifacts().stream().filter((artifact) -> "test".equals(artifact.getScope()) == test)
			.map((artifact) -> artifact.getGroupId() + ":" + artifact.getArtifactId()).collect(Collectors.toSet());
	}

}
