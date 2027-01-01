package io.aishield.report;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Stream;

import com.github.javaparser.JavaParser;
import com.github.javaparser.ParseResult;
import com.github.javaparser.ParserConfiguration;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.body.TypeDeclaration;

/** Fichiers Java du projet, lus sans être compilés. */
final class Sources {

	record Unit(String file, CompilationUnit tree) {

		Finding.Place at(Node node) {
			return new Finding.Place(this.file, node.getBegin().map((position) -> position.line).orElse(0));
		}

	}

	private final Map<String, Unit> byType = new LinkedHashMap<>();

	private final List<Unit> units = new ArrayList<>();

	private final List<String> unreadable = new ArrayList<>();

	static Sources load(List<Path> roots, Function<Path, String> names) throws IOException {
		Sources sources = new Sources();
		JavaParser parser = new JavaParser(new ParserConfiguration()
			.setLanguageLevel(ParserConfiguration.LanguageLevel.BLEEDING_EDGE)
			.setAttributeComments(false));
		for (Path root : roots) {
			if (!Files.isDirectory(root)) {
				continue;
			}
			try (Stream<Path> files = Files.walk(root)) {
				for (Path file : files.filter((path) -> path.toString().endsWith(".java")).sorted().toList()) {
					ParseResult<CompilationUnit> result = parser.parse(file);
					if (result.isSuccessful() && result.getResult().isPresent()) {
						sources.add(new Unit(names.apply(file), result.getResult().get()));
					}
					else {
						sources.unreadable.add(names.apply(file));
					}
				}
			}
		}
		return sources;
	}

	private void add(Unit unit) {
		this.units.add(unit);
		String prefix = unit.tree().getPackageDeclaration().map((p) -> p.getNameAsString() + ".").orElse("");
		for (TypeDeclaration<?> type : unit.tree().getTypes()) {
			this.byType.put(prefix + type.getNameAsString(), unit);
		}
	}

	List<Unit> units() {
		return this.units;
	}

	List<String> unreadable() {
		return this.unreadable;
	}

	/** Emplacement d'une classe, ou d'une de ses méthodes si {@code method} n'est pas null. */
	Finding.Place find(String className, String method, int parameters) {
		int nested = className.indexOf('$');
		Unit unit = this.byType.get((nested > 0) ? className.substring(0, nested) : className);
		if (unit == null) {
			return new Finding.Place(className, 0);
		}
		String simple = className.substring(Math.max(className.lastIndexOf('.'), className.lastIndexOf('$')) + 1);
		TypeDeclaration<?> type = null;
		for (TypeDeclaration<?> candidate : unit.tree().findAll(TypeDeclaration.class)) {
			if (candidate.getNameAsString().equals(simple)) {
				type = candidate;
				break;
			}
		}
		if (type == null) {
			return new Finding.Place(unit.file(), 0);
		}
		if (method != null) {
			for (MethodDeclaration candidate : type.getMethodsByName(method)) {
				if (candidate.getParameters().size() == parameters) {
					return unit.at(candidate.getName());
				}
			}
		}
		return unit.at(type.getName());
	}

}
