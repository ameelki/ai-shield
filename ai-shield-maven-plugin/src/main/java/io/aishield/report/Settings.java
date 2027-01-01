package io.aishield.report;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.error.YAMLException;
import org.yaml.snakeyaml.nodes.MappingNode;
import org.yaml.snakeyaml.nodes.Node;
import org.yaml.snakeyaml.nodes.NodeTuple;
import org.yaml.snakeyaml.nodes.ScalarNode;
import org.yaml.snakeyaml.nodes.SequenceNode;

/** Réglages des fichiers {@code application*} et {@code bootstrap*}, tous profils confondus, avec leur ligne. */
final class Settings {

	private static final Pattern FILE = Pattern.compile("(?:application|bootstrap)(?:-(.+))?\\.(yml|yaml|properties)");

	private static final Pattern PLACEHOLDER = Pattern.compile("\\$\\{([^:{}]+)(?::([^{}]*))?}");

	private static final Set<String> LOCAL_PROFILES = Set.of("test", "tests", "dev", "development", "local", "demo", "h2", "hsqldb");

	/** Un réglage. {@code key} est la forme canonique : minuscules, sans tiret ni soulignement. */
	record Entry(String key, String name, String value, String profile, Finding.Place place) {

		/** Valeur lisible sans variable d'environnement : {@code ${X:abc}} donne « abc », {@code ${X}} donne null. */
		String knownValue() {
			Matcher matcher = PLACEHOLDER.matcher(this.value);
			StringBuilder result = new StringBuilder();
			while (matcher.find()) {
				if (matcher.group(2) == null) {
					return null;
				}
				matcher.appendReplacement(result, Matcher.quoteReplacement(matcher.group(2)));
			}
			String known = matcher.appendTail(result).toString().strip();
			return known.contains("${") ? null : known;
		}

		boolean is(String expected) {
			return expected.equalsIgnoreCase(knownValue());
		}

		/** Vrai pour un profil dont le nom indique qu'il ne sert pas en production. */
		boolean local() {
			return this.profile != null && Stream.of(this.profile.split("[,&|()! ]+"))
				.filter((name) -> !name.isBlank())
				.allMatch((name) -> LOCAL_PROFILES.contains(name.toLowerCase(Locale.ROOT)));
		}

	}

	private final List<Entry> entries = new ArrayList<>();

	private final List<String> unreadable = new ArrayList<>();

	static Settings load(List<Path> directories, Function<Path, String> names) throws IOException {
		Settings settings = new Settings();
		for (Path root : directories) {
			for (Path directory : List.of(root, root.resolve("config"))) {
				if (!Files.isDirectory(directory)) {
					continue;
				}
				try (Stream<Path> files = Files.list(directory)) {
					for (Path file : files.sorted().toList()) {
						Matcher matcher = FILE.matcher(file.getFileName().toString());
						if (matcher.matches()) {
							settings.read(file, names.apply(file), matcher.group(1), matcher.group(2).equals("properties"));
						}
					}
				}
			}
		}
		return settings;
	}

	List<Entry> all() {
		return this.entries;
	}

	List<String> unreadable() {
		return this.unreadable;
	}

	/** Réglages portant exactement ce nom, écrit comme dans la documentation Spring. */
	List<Entry> named(String... names) {
		List<String> keys = Stream.of(names).map(Settings::canonical).toList();
		return this.entries.stream().filter((entry) -> keys.contains(entry.key())).toList();
	}

	/** Comme {@link #named}, et accepte aussi une liste YAML : {@code nom[0]}, {@code nom[1]}… */
	List<Entry> listed(String name) {
		String key = canonical(name);
		return this.entries.stream()
			.filter((entry) -> entry.key().equals(key) || entry.key().startsWith(key + "["))
			.toList();
	}

	List<Entry> under(String prefix) {
		String start = canonical(prefix);
		return this.entries.stream().filter((entry) -> entry.key().startsWith(start)).toList();
	}

	static String canonical(String name) {
		return name.toLowerCase(Locale.ROOT).replace("-", "").replace("_", "");
	}

	private void read(Path file, String display, String profile, boolean properties) throws IOException {
		// Un octet invalide ne doit pas arrêter la lecture : certains vieux fichiers sont en ISO-8859-1.
		String text = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
		List<Entry> document = new ArrayList<>();
		if (properties) {
			readProperties(text, display, profile, document);
			return;
		}
		try {
			for (Node node : new Yaml(new LoaderOptions()).composeAll(new StringReader(text))) {
				document.clear();
				flatten("", node, display, document, 0);
				close(document, profile);
			}
		}
		catch (YAMLException ex) {
			this.unreadable.add(display);
		}
	}

	private void readProperties(String text, String display, String profile, List<Entry> document) {
		String[] lines = text.split("\\R", -1);
		for (int i = 0; i < lines.length; i++) {
			String line = lines[i].strip();
			int start = i + 1;
			if (line.equals("#---") || line.equals("!---")) {
				close(document, profile);
				document.clear();
				continue;
			}
			if (line.isEmpty() || line.startsWith("#") || line.startsWith("!")) {
				continue;
			}
			while (line.endsWith("\\") && i + 1 < lines.length) {
				line = line.substring(0, line.length() - 1) + lines[++i].strip();
			}
			String[] parts = line.split("\\s*[=:]\\s*|\\s+", 2);
			add(parts[0], (parts.length > 1) ? parts[1] : "", display, start, document);
		}
		close(document, profile);
	}

	private void flatten(String path, Node node, String display, List<Entry> document, int depth) {
		if (depth > 50) {
			return; // Alias YAML qui se contient lui-même.
		}
		if (node instanceof MappingNode mapping) {
			for (NodeTuple tuple : mapping.getValue()) {
				if (tuple.getKeyNode() instanceof ScalarNode key) {
					flatten(path.isEmpty() ? key.getValue() : path + "." + key.getValue(), tuple.getValueNode(), display,
							document, depth + 1);
				}
			}
		}
		else if (node instanceof SequenceNode sequence) {
			for (int i = 0; i < sequence.getValue().size(); i++) {
				flatten(path + "[" + i + "]", sequence.getValue().get(i), display, document, depth + 1);
			}
		}
		else if (node instanceof ScalarNode scalar && !path.isEmpty()) {
			add(path, scalar.getValue(), display, scalar.getStartMark().getLine() + 1, document);
		}
	}

	private static void add(String name, String value, String display, int line, List<Entry> document) {
		document.add(new Entry(canonical(name), name, value, null, new Finding.Place(display, line)));
	}

	/** Fin d'un document : son profil vient du nom du fichier ou de {@code spring.config.activate.on-profile}. */
	private void close(List<Entry> document, String fileProfile) {
		String profile = document.stream()
			.filter((entry) -> Set.of("spring.config.activate.onprofile", "spring.profiles").contains(entry.key()))
			.map(Entry::value)
			.findFirst()
			.orElse(fileProfile);
		document.forEach((entry) -> this.entries
			.add(new Entry(entry.key(), entry.name(), entry.value(), profile, entry.place())));
	}

	/** Réglages regroupés par élément de liste : {@code prefix[0].name} et {@code prefix[0].roles} vont ensemble. */
	Map<String, List<Entry>> items(String prefix) {
		Pattern item = Pattern.compile(Pattern.quote(canonical(prefix)) + "\\[\\d+]");
		Map<String, List<Entry>> result = new java.util.LinkedHashMap<>();
		for (Entry entry : this.entries) {
			Matcher matcher = item.matcher(entry.key());
			if (matcher.lookingAt()) {
				result.computeIfAbsent(entry.place().file() + "|" + entry.profile() + "|" + matcher.group(),
						(key) -> new ArrayList<>()).add(entry);
			}
		}
		return result;
	}

}
