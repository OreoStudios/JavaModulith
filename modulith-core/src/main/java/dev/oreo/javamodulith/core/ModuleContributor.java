package dev.oreo.javamodulith.core;
import java.util.Collection;
/** ServiceLoader SPI for classpath-visible modules. */
public interface ModuleContributor {
    Collection<Class<? extends ModulithModule>> modules();
}
