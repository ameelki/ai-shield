package io.aishield.report;

/**
 * Un point relevé. {@code certain} est faux quand le code ne suffit pas à conclure : une personne doit vérifier.
 * {@code line} vaut 0 quand le point concerne tout le fichier ou tout le projet.
 */
public record Finding(Severity severity, boolean certain, String file, int line, String message) {

	static final String WHOLE_PROJECT = "Projet";

	static Finding problem(Severity severity, Place place, String message) {
		return new Finding(severity, true, place.file(), place.line(), message);
	}

	static Finding toCheck(Severity severity, Place place, String message) {
		return new Finding(severity, false, place.file(), place.line(), message);
	}

	public String location() {
		return (this.line > 0) ? this.file + ":" + this.line : this.file;
	}

	record Place(String file, int line) {

		static final Place PROJECT = new Place(WHOLE_PROJECT, 0);

	}

}
