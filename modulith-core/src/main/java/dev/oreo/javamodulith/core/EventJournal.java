package dev.oreo.javamodulith.core;
import java.util.*;
/** Optional publication tracking SPI. Publication tracking with optional recovery support. */
public interface EventJournal {
    UUID begin(String eventType, String listenerId, String payload);
    void complete(UUID id);
    void fail(UUID id, String message);
    long incompleteCount();
    /** Failed publications available for explicit recovery; legacy journals may return none. */
    default List<FailedEventPublication> failedPublications() { return List.of(); }
    /** Atomically transition a failed publication back to pending; false if already claimed. */
    default boolean claimFailed(UUID id) { return false; }
    static EventJournal noop() { return Noop.INSTANCE; }
    enum Noop implements EventJournal {
        INSTANCE;
        public UUID begin(String eventType, String listenerId, String payload) { return UUID.randomUUID(); }
        public void complete(UUID id) { }
        public void fail(UUID id, String message) { }
        public long incompleteCount() { return 0; }
    }
}
