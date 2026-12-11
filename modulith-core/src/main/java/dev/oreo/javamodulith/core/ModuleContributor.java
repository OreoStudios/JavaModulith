package dev.oreo.javamodulith.core;
import java.util.Collection;
import java.util.Map;
/** ServiceLoader SPI for classpath-visible modules. */
public interface ModuleContributor {
    Collection<Class<? extends ModulithModule>> modules();
    default Map<String, ? extends Collection<Class<?>>> components() { return Map.of(); }
}
