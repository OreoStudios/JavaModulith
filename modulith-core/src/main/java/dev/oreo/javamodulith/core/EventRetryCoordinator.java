package dev.oreo.javamodulith.core;
import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.*;
import java.util.logging.*;
/** Optional bounded periodic retry, on a host-owned scheduler separate from the event executor. */
public final class EventRetryCoordinator implements AutoCloseable {
    private final ScheduledFuture<?> task;
    public EventRetryCoordinator(EventBus bus, ScheduledExecutorService scheduler, Duration interval, int batch, Logger logger) {
        Objects.requireNonNull(bus); Objects.requireNonNull(scheduler); Objects.requireNonNull(logger);
        long delay = Objects.requireNonNull(interval).toMillis();
        if (delay < 1 || batch < 1) throw new IllegalArgumentException("Positive interval and batch required");
        task = scheduler.scheduleWithFixedDelay(() -> {
            try { bus.recoverFailed(batch); }
            catch (RuntimeException error) { logger.log(Level.WARNING, "Event retry pass failed", error); }
        }, delay, delay, TimeUnit.MILLISECONDS);
    }
    /** Does not interrupt in-flight recovery or shut down the supplied scheduler. */
    @Override public void close() { task.cancel(false); }
}
