package dev.oreo.javamodulith.core;
/** Typed factory invoked once per module start, after required providers are running. */
@FunctionalInterface
public interface ModuleFunctor<P, M extends ModulithModule> {
    M create(P parameters, ModuleContext context);
}
