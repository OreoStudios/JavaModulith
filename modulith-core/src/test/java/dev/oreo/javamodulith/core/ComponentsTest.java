package dev.oreo.javamodulith.core;
import org.junit.jupiter.api.Test;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

class ComponentsTest {
    @ModuleComponent static class Repository implements AutoCloseable {
        final AtomicInteger closed;
        Repository(AtomicInteger closed) { this.closed = closed; }
        public void close() { closed.incrementAndGet(); }
    }
    @ModuleComponent static class Service {
        final Repository repo;
        Service(Repository repo) { this.repo = repo; }
    }
    @ApplicationModule("test") static class App implements ModulithModule {
        final Service service;
        App(Service service) { this.service=service; }
        public void start(ModuleContext ctx) {
            assertSame(service, ctx.components().require(Service.class));
            assertSame(service.repo, ctx.components().require(Repository.class));
        }
    }
    @Test void injectAndCloseModuleLocalComponents() {
        var closed=new AtomicInteger();
        try(var runtime=ModuleRuntime.builder().module(App.class)
                .externalService(AtomicInteger.class,closed)
                .component("test",Service.class).component("test",Repository.class).start()) {
            assertTrue(runtime.catalog().find("test").isPresent());
            runtime.restart("test");
            assertEquals(1,closed.get());
        }
        assertEquals(2,closed.get());
    }
    @ModuleComponent static class A { A(B b) {} }
    @ModuleComponent static class B { B(A a) {} }
    @Test void detectsComponentCycle() {
        assertThrows(ModulithException.class, () -> ModuleRuntime.builder().module(App.class)
                .component("test",A.class).component("test",B.class).start());
    }
}
