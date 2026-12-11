package dev.oreo.javamodulith.core;
import org.junit.jupiter.api.Test;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

class ConfigurationInjectionTest {
    @ModuleApi("balance") public interface Balance { int amount(); }
    @ApplicationModule("bank") static class Bank implements ModulithModule {
        public void start(ModuleContext ctx) { ctx.services().publish(Balance.class, () -> 9); }
    }
    record Settings(@ConfigRange(min=1,max=10) int limit) {}
    @ApplicationModule(value="shop", dependencies="bank", configuration=true)
    static class Shop implements ModulithModule {
        final Balance balance;
        final AtomicInteger current;
        @Inject Shop(Balance balance, AtomicInteger current) { this.balance=balance; this.current=current; }
        public void start(ModuleContext ctx) { reload(ctx); }
        public void reload(ModuleContext ctx) { current.set(balance.amount()+ctx.config(Settings.class).limit()); }
    }
    @Test void injectAndReloadWithoutRecreatingModule() {
        var current=new AtomicInteger();
        var config=new MapModuleConfiguration(Map.of("limit", 3));
        try(var runtime=ModuleRuntime.builder().module(Bank.class).module(Shop.class)
                .externalService(AtomicInteger.class,current)
                .configurationProvider(d -> config).start()) {
            assertEquals(12,current.get());
            config.set("limit",5);
            runtime.reload("shop");
            assertEquals(14,current.get());
            config.set("limit",20);
            assertThrows(ModulithException.class, () -> runtime.reload("shop"));
            assertEquals(ModuleState.RUNNING,runtime.states().get("shop"));
        }
    }
}
