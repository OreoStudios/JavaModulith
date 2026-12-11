package dev.oreo.javamodulith.core;

import org.junit.jupiter.api.Test;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

class NamedInstanceLifecycleTest {
    @ModuleApi("wallet") public interface Wallet { int balance(); }
    @ApplicationModule("wallet")
    public static class WalletModule implements ModulithModule {
        private final int balance;
        private final AtomicInteger closed;
        WalletModule(int balance, AtomicInteger closed) { this.balance = balance; this.closed = closed; }
        public void start(ModuleContext ctx) {
            ctx.services().publish(Wallet.class, () -> balance);
            ctx.lifecycle().onClose(closed::incrementAndGet);
        }
    }
    @ApplicationModule(value="checkout", dependencies="wallet")
    public static class Checkout implements ModulithModule {
        public void start(ModuleContext ctx) {
            assertEquals(10, ctx.services().require("wallet.east", Wallet.class).balance());
            assertEquals(20, ctx.services().require(new ServiceKey<>("wallet.west", Wallet.class)).balance());
            assertThrows(ModulithException.class, () -> ctx.services().require(Wallet.class));
        }
    }
    @Test void namedInstancesAreIsolatedAndDependenciesGuardStop() {
        var east = new AtomicInteger();
        var west = new AtomicInteger();
        try (var runtime = ModuleRuntime.builder()
                .bind("wallet.east", WalletModule.class, 10, (p, ctx) -> new WalletModule(p, east))
                .bind("wallet.west", WalletModule.class, 20, (p, ctx) -> new WalletModule(p, west))
                .bind("checkout", Checkout.class, "", (p, ctx) -> new Checkout())
                .dependsOn("checkout", "wallet.east::wallet", "wallet.west::wallet")
                .start()) {
            assertThrows(ModuleDependencyException.class, () -> runtime.stop("wallet.east"));
            runtime.stop("checkout");
            runtime.restart("wallet.east");
            assertEquals(1, east.get());
            assertEquals(0, west.get());
            assertEquals(ModuleState.RUNNING, runtime.states().get("wallet.west"));
            runtime.start("checkout");
        }
        assertEquals(2, east.get());
        assertEquals(1, west.get());
    }
    @Test void functorUsesDefaultIdAndRunsAgainOnRestart() {
        var closed = new AtomicInteger();
        try (var runtime = ModuleRuntime.builder()
                .functor(WalletModule.class, 10, (p, ctx) -> new WalletModule(p, closed)).start()) {
            runtime.restart("wallet");
            assertEquals(1, closed.get());
        }
        assertEquals(2, closed.get());
    }
}
