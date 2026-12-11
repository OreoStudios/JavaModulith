package dev.oreo.javamodulith.core;
import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Supplier;
import java.util.function.Function;
import java.util.logging.*;
/** Platform-independent application orchestrator. Explicit module registration, deterministic lifecycle. */
public final class ModuleRuntime implements AutoCloseable {
    private final List<ModuleDescriptor> order;
    private final Map<String, Function<ModuleContext, ? extends ModulithModule>> factories;
    private final Map<Class<?>, Object> external;
    private final Logger logger;
    private final EventJournal journal;
    private final EventBus events;
    private final Map<String, Long> moduleStarts = new HashMap<>(), moduleStops = new HashMap<>(), startupNanos = new HashMap<>();
    private final Set<String> namedInstances;
    private final ModuleConfigurationProvider configurations;
    private final Map<String,List<Class<?>>> componentTypes;
    private final ModuleCatalog catalog;
    private final ConcurrentHashMap<ServiceKey<?>, ModuleServices.ServiceEntry> services = new ConcurrentHashMap<>();
    private final LinkedHashMap<String, Running> running = new LinkedHashMap<>();
    private final LinkedHashMap<String, ModuleState> states = new LinkedHashMap<>();
    private boolean started;
    private boolean stopped;

    private ModuleRuntime(List<ModuleDescriptor> order,
        Map<String, Function<ModuleContext, ? extends ModulithModule>> factories,
        Map<Class<?>, Object> external, Logger logger, Executor executor, EventJournal journal, Set<String> namedInstances, ModuleConfigurationProvider configurations, List<EventPayloadCodec<?>> codecs, Map<String,List<Class<?>>> componentTypes) {
        this.namedInstances = Set.copyOf(namedInstances);
        this.configurations = configurations;
        this.componentTypes = Map.copyOf(componentTypes);
        this.catalog = ModuleCatalog.of(order);
        this.order=order; this.factories=Map.copyOf(factories); this.external=Map.copyOf(external);
        this.logger=logger; this.journal=journal; this.events=new EventBus(executor,journal);
        codecs.forEach(this.events::registerCodec);
        order.forEach(d -> states.put(d.id(), ModuleState.DISCOVERED));
    }
    public static Builder builder() { return new Builder(); }
    /** Spring-style convenience bootstrap: ModuleRuntime.scan("com.example.app").start(). */
    public static Builder scan(String basePackage) { return builder().basePackage(basePackage); }
    public synchronized ModuleRuntime start() {
        if (started) return this;
        if (stopped) throw new ModulithException("ModuleRuntime cannot restart after stop(); build a new instance");
        try {
            for (ModuleDescriptor descriptor : order) startOne(descriptor);
            started=true;
            return this;
        } catch (RuntimeException exception) {
            try { stopStartedModules(); } catch (RuntimeException cleanup) { exception.addSuppressed(cleanup); }
            stopped=true;
            throw exception;
        }
    }
    private void startOne(ModuleDescriptor descriptor) {
        long startNanos = System.nanoTime();
        states.put(descriptor.id(), ModuleState.STARTING);
        LifecycleScope scope = new LifecycleScope();
        ModuleServices moduleServices = new ModuleServices(descriptor.id(), descriptor.parsedDependencies(), descriptor.modulePackage(), services);
        try {
            ModuleConfiguration config = configurationEnabled(descriptor)
                ? Objects.requireNonNull(configurations.load(descriptor), "configuration provider returned null")
                : ModuleConfiguration.empty();
            ModuleContext context = new ModuleContext(descriptor.id(), moduleServices, events, scope, external,
                Logger.getLogger(logger.getName()+"."+descriptor.id()), namedInstances.contains(descriptor.id()), config, componentTypes.getOrDefault(descriptor.id(), List.of()));
            context.components().initialize();
            ModulithModule instance = Objects.requireNonNull(factories.get(descriptor.id()).apply(context), "module factory returned null");
            // Ensure services, scope, and listener registrations are rolled back if start() fails.
            instance.start(context);
            context.listen(instance);
            running.put(descriptor.id(), new Running(descriptor, instance, scope, context));
            states.put(descriptor.id(), ModuleState.RUNNING);
            moduleStarts.merge(descriptor.id(), 1L, Long::sum);
            startupNanos.put(descriptor.id(), System.nanoTime() - startNanos);
            logger.info(() -> "[JavaModulith] Started " + descriptor.id());
        } catch (Exception exception) {
            states.put(descriptor.id(), ModuleState.FAILED);
            try { scope.close(); } catch (RuntimeException cleanup) { exception.addSuppressed(cleanup); }
            services.entrySet().removeIf(entry -> entry.getValue().owner().equals(descriptor.id()));
            throw new ModulithException("Failed to start module: " + descriptor.id(), exception);
        }
    }
    /** Start a stopped instance after all required providers are running. */
    public synchronized void start(String id) {
        requireActive();
        ModuleDescriptor descriptor = descriptor(id);
        if (states.get(id) == ModuleState.RUNNING) return;
        if (states.get(id) == ModuleState.STARTING || states.get(id) == ModuleState.STOPPING)
            throw new ModulithException("Module is transitioning: " + id);
        for (ModuleDependency dep : descriptor.parsedDependencies()) {
            if (states.get(dep.moduleId()) != ModuleState.RUNNING)
                throw new ModuleDependencyException("Required provider is not running: " + dep.moduleId());
        }
        startOne(descriptor);
    }
    /** Stop only the selected module; reject if a running dependent requires it. */
    public synchronized void stop(String id) {
        requireActive();
        descriptor(id);
        if (states.get(id) == ModuleState.STARTING || states.get(id) == ModuleState.STOPPING)
            throw new ModulithException("Module is transitioning: " + id);
        if (!running.containsKey(id)) return;
        for (Running other : running.values()) {
            if (other.descriptor().parsedDependencies().stream().anyMatch(dep -> dep.moduleId().equals(id)))
                throw new ModuleDependencyException("Running module " + other.descriptor().id() + " requires " + id);
        }
        stopOne(running.get(id));
    }
    public synchronized void restart(String id) {
        requireActive();
        descriptor(id);
        stop(id);
        start(id);
    }
    /** Reload the existing configuration and notify an opt-in running module. */
    public synchronized void reload(String id) {
        requireActive();
        ModuleDescriptor descriptor = descriptor(id);
        Running one = running.get(id);
        if (one == null || states.get(id) != ModuleState.RUNNING)
            throw new ModulithException("Module is not running: " + id);
        if (!configurationEnabled(descriptor))
            throw new ModulithException("Configuration is not enabled: " + id);
        try {
            one.context().config().reload();
            one.instance().reload(one.context());
        } catch (Exception exception) {
            throw new ModulithException("Failed to reload " + id, exception);
        }
    }
    private static boolean configurationEnabled(ModuleDescriptor descriptor) {
        ApplicationModule annotation = descriptor.implementation().getAnnotation(ApplicationModule.class);
        Package root = descriptor.implementation().getClassLoader().getDefinedPackage(descriptor.modulePackage());
        ApplicationModule packageMetadata = root == null ? null : root.getAnnotation(ApplicationModule.class);
        return (annotation != null && annotation.configuration())
            || (packageMetadata != null && packageMetadata.configuration());
    }
    private void requireActive() {
        if (!started || stopped) throw new ModulithException("Runtime is not running");
    }
    private ModuleDescriptor descriptor(String id) {
        return order.stream().filter(d -> d.id().equals(id)).findFirst()
            .orElseThrow(() -> new ModulithException("Unknown module: " + id));
    }
    public synchronized void stop() {
        if (stopped) return;
        stopped=true;
        started=false;
        stopStartedModules();
    }
    private void stopStartedModules() {
        List<Running> reverse = new ArrayList<>(running.values());
        Collections.reverse(reverse);
        RuntimeException failure=null;
        for (Running one : reverse) {
            try { stopOne(one); }
            catch (RuntimeException exception) {
                if (failure == null) failure = exception; else failure.addSuppressed(exception);
            }
        }
        if (failure != null) throw failure;
    }
    private void stopOne(Running one) {
        String id = one.descriptor().id();
        states.put(id, ModuleState.STOPPING);
        RuntimeException failure = null;
        try { one.instance().stop(); }
        catch (Exception exception) {
            logger.log(Level.WARNING, "Error stopping " + id, exception);
            failure = new ModulithException("Failed to stop " + id, exception);
        }
        try { if (configurationEnabled(one.descriptor())) one.context().config().save(); }
        catch (RuntimeException exception) {
            if (failure == null) failure = exception; else failure.addSuppressed(exception);
        }
        try { one.scope().close(); }
        catch (RuntimeException exception) {
            if (failure == null) failure = exception; else failure.addSuppressed(exception);
        } finally {
            running.remove(id);
            services.entrySet().removeIf(entry -> entry.getValue().owner().equals(id));
            states.put(id, ModuleState.STOPPED);
            moduleStops.merge(id, 1L, Long::sum);
        }
        if (failure != null) throw failure;
    }
    public synchronized Map<String, ModuleState> states() { return Map.copyOf(states); }
    public List<ModuleDescriptor> modules() { return order; }
    public ModuleCatalog catalog() { return catalog; }
    public EventBus events() { return events; }
    public RuntimeDiagnostics diagnostics() {
        return new RuntimeDiagnostics(states(),order.stream().map(ModuleDescriptor::id).toList(),services.size(),
            events.eventsPublished(),events.handlersCompleted(),events.handlersFailed(),journal.incompleteCount());
    }
    public synchronized ModulithMetrics metrics() {
        return new ModulithMetrics(events.eventsPublished(), events.handlersInvoked(), events.handlersCompleted(), events.handlersFailed(),
            moduleStarts, moduleStops, startupNanos);
    }
    public String architectureJson() { return ModuleArchitectureReport.json(order); }
    public String architectureMarkdown() { return ModuleArchitectureReport.markdown(order); }
    public String graphMermaid() { return ModuleGraphExporter.mermaid(order); }
    public String graphGraphviz() { return ModuleGraphExporter.graphviz(order); }
    @Override public void close() { stop(); }
    private record Running(ModuleDescriptor descriptor,ModulithModule instance,LifecycleScope scope, ModuleContext context) { }

    public static final class Builder {
        private final LinkedHashMap<Class<? extends ModulithModule>,Supplier<? extends ModulithModule>> factories = new LinkedHashMap<>();
        private final LinkedHashMap<String,PackageModuleDiscovery.DiscoveredModule> discovered = new LinkedHashMap<>();
        private final LinkedHashMap<String, Bound> bindings = new LinkedHashMap<>();
        private record Bound(ModuleDescriptor descriptor, Function<ModuleContext, ? extends ModulithModule> factory) {}
        private String targetModule;
        private final Map<String, LinkedHashSet<Class<?>>> components = new LinkedHashMap<>();
        public Builder component(String moduleId, Class<?> type) {
            Objects.requireNonNull(moduleId); Objects.requireNonNull(type);
            if (!type.isAnnotationPresent(ModuleComponent.class) || type.isInterface() || Modifier.isAbstract(type.getModifiers()))
                throw new ModulithException("Expected concrete @ModuleComponent: " + type.getName());
            components.computeIfAbsent(moduleId, ignored -> new LinkedHashSet<>()).add(type);
            return this;
        }
        private final Map<Class<?>,Object> external = new LinkedHashMap<>();
        private Logger logger=Logger.getLogger("JavaModulith");
        private Executor executor=ForkJoinPool.commonPool();
        private EventJournal journal=EventJournal.noop();
        private final List<EventPayloadCodec<?>> codecs = new ArrayList<>();
        private ModuleConfigurationProvider configurations = ModuleConfigurationProvider.none();
        private final Set<Class<? extends ModulithModule>> injected = new HashSet<>();
        public Builder module(Class<? extends ModulithModule> type) {
            module(type, () -> create(type));
            injected.add(type);
            return this;
        }
        public Builder module(Class<? extends ModulithModule> type, Supplier<? extends ModulithModule> factory) {
            Objects.requireNonNull(type); Objects.requireNonNull(factory);
            if (factories.putIfAbsent(type,factory)!=null) throw new ModulithException("Module registered twice: "+type.getName());
            return this;
        }
        /** Configure one parameterized instance using the declared module ID. */
        public <P, M extends ModulithModule> Builder functor(Class<M> type, P parameters, ModuleFunctor<P, M> functor) {
            return bind(describe(type).id(), type, parameters, functor);
        }
        /** Bind a named instance. Dependencies default to the module annotation. */
        public <P, M extends ModulithModule> Builder bind(String id, Class<M> type, P parameters, ModuleFunctor<P, M> functor) {
            Objects.requireNonNull(id); Objects.requireNonNull(functor);
            ModuleDescriptor template = describe(type);
            ModuleDescriptor descriptor = new ModuleDescriptor(id, template.dependencies(), type, template.modulePackage());
            if (bindings.putIfAbsent(id, new Bound(descriptor, ctx -> functor.create(parameters, ctx))) != null)
                throw new ModulithException("Duplicate binding: " + id);
            return this;
        }
        /** Replace the declared dependencies of a binding with explicit instance selectors. */
        public Builder dependsOn(String id, String... selectors) {
            Bound bound = bindings.get(id);
            if (bound == null) throw new ModulithException("Unknown binding: " + id);
            ModuleDescriptor d = bound.descriptor();
            bindings.put(id, new Bound(new ModuleDescriptor(id, List.of(selectors), d.implementation(), d.modulePackage()), bound.factory()));
            return this;
        }
        public Builder discoverContributors(ClassLoader loader) {
            ServiceLoader.load(ModuleContributor.class, Objects.requireNonNull(loader))
                .forEach(contributor -> {
                    modules(contributor.modules());
                    contributor.components().forEach((id, types) -> types.forEach(type -> component(id, type)));
                });
            return this;
        }
        public Builder discoverContributors() {
            return discoverContributors(Thread.currentThread().getContextClassLoader());
        }
        public Builder modules(Collection<Class<? extends ModulithModule>> types) { types.forEach(this::module); return this; }

        /**
         * Discover direct child packages of the application base package, as in
         * Spring Modulith. Package metadata belongs in package-info.java.
         * Explicit module(Class) registration remains available for migration.
         */
        public Builder basePackage(String packageName) {
            for (var module : PackageModuleDiscovery.discover(packageName)) {
                if (discovered.putIfAbsent(module.descriptor().id(), module) != null)
                    throw new ModulithException("Duplicate discovered module id: " + module.descriptor().id());
            }
            return this;
        }

        /** Alias of basePackage for users migrating from explicit registration. */
        public Builder scan(String packageName) { return basePackage(packageName); }

        /**
         * Limit startup to the selected module and its transitive dependencies.
         * Useful for package-focused tests. All discovered modules are still
         * validated before selecting the lifecycle subset.
         */
        public Builder targetModule(String moduleId) {
            this.targetModule = Objects.requireNonNull(moduleId, "moduleId");
            return this;
        }
        public <T> Builder externalService(Class<T> type,T service) {
            Objects.requireNonNull(type); Objects.requireNonNull(service);
            if(!type.isInstance(service)) throw new IllegalArgumentException("Wrong external service implementation");
            external.put(type,service); return this;
        }
        public Builder logger(Logger logger) { this.logger=Objects.requireNonNull(logger); return this; }
        public Builder eventExecutor(Executor executor) { this.executor=Objects.requireNonNull(executor); return this; }
        public Builder configurationProvider(ModuleConfigurationProvider provider) { this.configurations=Objects.requireNonNull(provider); return this; }
        public Builder eventCodec(EventPayloadCodec<?> codec) { codecs.add(Objects.requireNonNull(codec)); return this; }
        public Builder eventJournal(EventJournal journal) { this.journal=Objects.requireNonNull(journal); return this; }
        public ModuleRuntime build() {
            List<ModuleDescriptor> descriptors = new ArrayList<>();
            Map<String, Function<ModuleContext, ? extends ModulithModule>> byId = new LinkedHashMap<>();
            for (var entry : factories.entrySet()) {
                ModuleDescriptor descriptor = describe(entry.getKey());
                boolean inject = injected.contains(entry.getKey());
                if (byId.putIfAbsent(descriptor.id(), ctx -> inject ? createInjected(entry.getKey(), ctx) : entry.getValue().get()) != null)
                    throw new ModulithException("Duplicate module id: " + descriptor.id());
                descriptors.add(descriptor);
            }
            for (var item : discovered.values()) {
                ModuleDescriptor descriptor = item.descriptor();
                if (byId.putIfAbsent(descriptor.id(), ctx -> createInjected(descriptor.implementation(), ctx)) != null)
                    throw new ModulithException("Duplicate module id between explicit and discovered registration: " + descriptor.id());
                descriptors.add(descriptor);
            }
            for (Bound bound : bindings.values()) {
                ModuleDescriptor descriptor = bound.descriptor();
                if (byId.putIfAbsent(descriptor.id(), bound.factory()) != null)
                    throw new ModulithException("Duplicate module id: " + descriptor.id());
                descriptors.add(descriptor);
            }
            Map<String,List<Class<?>>> componentIndex = new LinkedHashMap<>();
            for (var item : discovered.values()) {
                componentIndex.put(item.descriptor().id(), item.components());
            }
            components.forEach((id, types) -> {
                if (!byId.containsKey(id)) throw new ModulithException("Unknown component owner: " + id);
                Set<Class<?>> all = new LinkedHashSet<>(componentIndex.getOrDefault(id, List.of()));
                all.addAll(types);
                componentIndex.put(id, List.copyOf(all));
            });
            List<ModuleDescriptor> ordered = ModuleGraph.validateAndSort(descriptors);
            if (targetModule != null) {
                Map<String,ModuleDescriptor> indexed = new LinkedHashMap<>();
                for (ModuleDescriptor descriptor : ordered) indexed.put(descriptor.id(), descriptor);
                if (!indexed.containsKey(targetModule))
                    throw new ModuleDependencyException("Unknown target module: " + targetModule);
                Set<String> needed = new LinkedHashSet<>();
                includeTransitive(targetModule, indexed, needed);
                ordered = ordered.stream().filter(module -> needed.contains(module.id())).toList();
            }
            return new ModuleRuntime(ordered,byId,external,logger,executor,journal,bindings.keySet(),configurations,codecs,componentIndex);
        }
        public ModuleRuntime start() { return build().start(); }

        private static void includeTransitive(
                String id, Map<String,ModuleDescriptor> indexed, Set<String> needed
        ) {
            if (!needed.add(id)) return;
            for (ModuleDependency dep : indexed.get(id).parsedDependencies()) {
                includeTransitive(dep.moduleId(), indexed, needed);
            }
        }
        private static ModuleDescriptor describe(Class<? extends ModulithModule> type) {
            ApplicationModule annotation=type.getAnnotation(ApplicationModule.class);
            if(annotation==null) throw new ModulithException("Missing @ApplicationModule: "+type.getName());
            String id = annotation.value().isBlank() ? type.getSimpleName() : annotation.value();
            if (annotation.allowedDependencies().length != 0 && annotation.dependencies().length != 0)
                throw new ModulithException("Use either allowedDependencies or legacy dependencies on " + type.getName());
            List<String> dependencies = annotation.allowedDependencies().length == 0
                    ? List.of(annotation.dependencies()) : List.of(annotation.allowedDependencies());
            return new ModuleDescriptor(id,dependencies,type);
        }
        static ModulithModule createInjected(Class<? extends ModulithModule> type, ModuleContext context) {
            Constructor<?>[] constructors = type.getDeclaredConstructors();
            List<Constructor<?>> marked = Arrays.stream(constructors).filter(c -> c.isAnnotationPresent(Inject.class)).toList();
            if (marked.size() > 1) throw new ModulithException("Multiple @Inject constructors: " + type.getName());
            Constructor<?> selected;
            if (marked.size() == 1) selected = marked.getFirst();
            else if (constructors.length == 1) selected = constructors[0];
            else return create(type);
            Object[] args = Arrays.stream(selected.getParameterTypes()).map(parameter -> {
                if (parameter == ModuleContext.class) return context;
                if (parameter == ModuleServices.class) return context.services();
                if (parameter == EventBus.class) return context.events();
                if (parameter == LifecycleScope.class) return context.lifecycle();
                if (parameter == ModuleConfiguration.class) return context.config();
                if (parameter == Logger.class) return context.logger();
                if (parameter == ModuleComponents.class) return context.components();
                if (context.components().has(parameter)) return context.components().require(parameter);
                if (context.hasExternal(parameter)) return context.external(parameter);
                return context.services().require(parameter);
            }).toArray();
            try {
                selected.setAccessible(true);
                return type.cast(selected.newInstance(args));
            } catch (ReflectiveOperationException exception) {
                throw new ModulithException("Cannot inject " + type.getName(), exception);
            }
        }
        static ModulithModule create(Class<? extends ModulithModule> type) {
            try {
                Constructor<? extends ModulithModule> ctor=type.getDeclaredConstructor(); ctor.setAccessible(true);
                return ctor.newInstance();
            } catch (ReflectiveOperationException exception) { throw new ModulithException("Cannot instantiate "+type.getName()+"; provide a factory",exception); }
        }
    }
}
