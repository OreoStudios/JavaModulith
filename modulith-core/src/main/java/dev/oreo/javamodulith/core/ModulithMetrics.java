package dev.oreo.javamodulith.core;
import java.util.Map;
/** Immutable cumulative counters and most recent successful startup duration in nanoseconds. */
public record ModulithMetrics(long eventsPublished, long listenerInvocations, long listenerCompletions, long listenerFailures,
                              Map<String, Long> moduleStarts, Map<String, Long> moduleStops, Map<String, Long> moduleStartupNanos) {
    public ModulithMetrics {
        moduleStarts = Map.copyOf(moduleStarts);
        moduleStops = Map.copyOf(moduleStops);
        moduleStartupNanos = Map.copyOf(moduleStartupNanos);
    }
}
