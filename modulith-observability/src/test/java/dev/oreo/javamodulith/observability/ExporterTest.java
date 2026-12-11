package dev.oreo.javamodulith.observability;
import dev.oreo.javamodulith.core.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ExporterTest {
    @ApplicationModule("sample") public static class Sample implements ModulithModule {}
    @Test void exposesRuntimeCountersAndArchitecture() {
        try(var runtime=ModuleRuntime.builder().module(Sample.class).start()) {
            runtime.events().publish("test");
            String text=ModulithPrometheusExporter.render(runtime);
            assertTrue(text.contains("java_modulith_events_published_total 1"));
            assertTrue(text.contains("java_modulith_module_starts_total{module=\"sample\"} 1"));
            assertTrue(runtime.architectureJson().contains("\"id\":\"sample\""));
            runtime.restart("sample");
            assertEquals(2L,runtime.metrics().moduleStarts().get("sample").longValue());
        }
    }
}
