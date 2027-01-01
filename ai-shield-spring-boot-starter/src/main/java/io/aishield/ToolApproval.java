package io.aishield;

/**
 * Validation humaine d'un outil sensible. À fournir par l'application.
 * Sans implémentation, un outil marqué {@code human-approval} est refusé.
 */
@FunctionalInterface
public interface ToolApproval {

	boolean isApproved(String tool, String arguments, Caller caller);

}
