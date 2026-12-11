package dev.oreo.javamodulith.core;
import java.util.*;
import java.util.logging.Logger;
/** Shared facilities available to an application module. */
public final class ModuleContext {
    private final String id;
    private final ModuleServices services;
    private final EventBus events;
    private final LifecycleScope lifecycle;
    private final Map<Class<?>, Object> external;
    private final Logger logger;
    private final boolean scopedListenerIds;
    private final ModuleConfiguration configuration;
    private final ModuleComponents components;
    ModuleContext(String id, ModuleServices services, EventBus events, LifecycleScope lifecycle,
                  Map<Class<?>, Object> external, Logger logger) {
        this(id, services, events, lifecycle, external, logger, false);
    }
    ModuleContext(String id, ModuleServices services, EventBus events, LifecycleScope lifecycle,
                  Map<Class<?>, Object> external, Logger logger, boolean scopedListenerIds) {
        this(id, services, events, lifecycle, external, logger, scopedListenerIds, ModuleConfiguration.empty());
    }
    ModuleContext(String id, ModuleServices services, EventBus events, LifecycleScope lifecycle,
                  Map<Class<?>, Object> external, Logger logger, boolean scopedListenerIds, ModuleConfiguration configuration) {
        this(id, services, events, lifecycle, external, logger, scopedListenerIds, configuration, List.of());
    }
    ModuleContext(String id, ModuleServices services, EventBus events, LifecycleScope lifecycle,
                  Map<Class<?>, Object> external, Logger logger, boolean scopedListenerIds, ModuleConfiguration configuration,
                  Collection<Class<?>> componentTypes) {
        this.configuration = Objects.requireNonNull(configuration);
        this.scopedListenerIds = scopedListenerIds;
        this.id=id; this.services=services; this.events=events; this.lifecycle=lifecycle; this.external=external; this.logger=logger;
        this.components = new ModuleComponents(this, componentTypes);
    }
    public String moduleId() { return id; }
    public ModuleServices services() { return services; }
    public EventBus events() { return events; }
    public LifecycleScope lifecycle() { return lifecycle; }
    public Logger logger() { return logger; }
    public ModuleComponents components() { return components; }
    public ModuleConfiguration config() { return configuration; }
    public <T extends Record> T config(Class<T> type) { return TypedModuleConfiguration.read(configuration, type); }
    boolean hasExternal(Class<?> type) { return external.containsKey(type); }
    public <T> T external(Class<T> type) {
        Object obj = external.get(Objects.requireNonNull(type));
        if (obj == null) throw new ModulithException("External service not provided: " + type.getName());
        return type.cast(obj);
    }
    /** Register a separate listener object, automatically unsubscribe when the owning module stops. */
    public void listen(Object listener) { events.register(listener, scopedListenerIds ? id : null).forEach(subscription -> lifecycle.onClose(subscription::close)); }
}
