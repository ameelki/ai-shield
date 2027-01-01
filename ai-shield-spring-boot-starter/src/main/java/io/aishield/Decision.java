package io.aishield;

/** Décision prise par un contrôle. OBSERVED = aurait été bloqué ou masqué en mode « block ». */
public enum Decision { ALLOWED, OBSERVED, MASKED, BLOCKED }
