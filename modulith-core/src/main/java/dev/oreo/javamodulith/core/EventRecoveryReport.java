package dev.oreo.javamodulith.core;
/** Counts for one bounded recovery pass. */
public record EventRecoveryReport(int completed, int failed, int skipped) {}
