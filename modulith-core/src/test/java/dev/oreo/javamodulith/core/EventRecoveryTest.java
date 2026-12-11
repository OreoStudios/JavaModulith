package dev.oreo.javamodulith.core;
import org.junit.jupiter.api.Test;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

class EventRecoveryTest {
    record Payment(int amount) {}
    static class Journal implements EventJournal {
        final Map<UUID, FailedEventPublication> entries = new LinkedHashMap<>();
        final Set<UUID> failed = new HashSet<>();
        public UUID begin(String type, String listener, String payload) {
            UUID id = UUID.randomUUID(); entries.put(id, new FailedEventPublication(id,type,listener,payload)); return id;
        }
        public void complete(UUID id) { entries.remove(id); failed.remove(id); }
        public void fail(UUID id,String message) { failed.add(id); }
        public long incompleteCount() { return entries.size(); }
        public List<FailedEventPublication> failedPublications() { return entries.values().stream().filter(p->failed.contains(p.id())).toList(); }
        public boolean claimFailed(UUID id) { return failed.remove(id); }
    }
    @Test void replaysOnlyOriginalFailedHandlerWithoutNewPublication() {
        var journal = new Journal();
        var bus = new EventBus(Runnable::run, journal);
        var attempts = new AtomicInteger();
        var successful = new AtomicInteger();
        bus.registerCodec(new EventPayloadCodec<Payment>() {
            public Class<Payment> eventType() { return Payment.class; }
            public String encode(Payment p) { return Integer.toString(p.amount()); }
            public Payment decode(String payload) { return new Payment(Integer.parseInt(payload)); }
        });
        bus.subscribe(Payment.class, "one", EventDelivery.SYNC, p -> {
            if (attempts.incrementAndGet()==1) throw new IllegalStateException("temporary");
            assertEquals(42,p.amount());
        });
        bus.subscribe(Payment.class, "two", EventDelivery.SYNC, p -> successful.incrementAndGet());
        assertThrows(EventDispatchException.class, () -> bus.publish(new Payment(42)));
        assertEquals(1,journal.incompleteCount());
        assertEquals(new EventRecoveryReport(1,0,0),bus.recoverFailed(10));
        assertEquals(0,journal.incompleteCount());
        assertEquals(1,successful.get());
        assertEquals(2,attempts.get());
    }
}
