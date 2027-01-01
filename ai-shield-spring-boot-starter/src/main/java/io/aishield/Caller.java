package io.aishield;

import java.util.Set;

/** Auteur de la requête. {@code key} sert aux compteurs et n'est jamais journalisé en clair. */
public record Caller(String key, Set<String> roles) {
}
