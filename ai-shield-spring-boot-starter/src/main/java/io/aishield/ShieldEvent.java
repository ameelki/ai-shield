package io.aishield;

import java.time.Instant;

/**
 * Événement de sécurité. Il ne contient jamais le texte du prompt ni de la réponse,
 * seulement une empreinte HMAC. {@code count} regroupe les répétitions rapprochées.
 */
public record ShieldEvent(String id, Instant timestamp, String requestId, String user, Control control,
		String rule, String tool, Decision decision, String promptHash, int count) {
}
