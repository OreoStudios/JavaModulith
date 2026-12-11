package dev.oreo.javamodulith.core;
import java.util.UUID;
/** Recoverable journal entry; replay targets the original listener only. */
public record FailedEventPublication(UUID id, String eventType, String listenerId, String payload) {}
