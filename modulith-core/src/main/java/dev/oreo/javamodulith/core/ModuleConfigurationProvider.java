package dev.oreo.javamodulith.core;

/** Loads configuration for modules that opt in through {@link ApplicationModule#configuration()}. */
@FunctionalInterface
public interface ModuleConfigurationProvider {
    ModuleConfiguration load(ModuleDescriptor descriptor);

    static ModuleConfigurationProvider none() {
        return descriptor -> ModuleConfiguration.empty();
    }
}
