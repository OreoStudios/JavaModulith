package dev.oreo.javamodulith.core;

import java.lang.reflect.Modifier;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/** Access-controlled service registry facade for the owning module. */
public final class ModuleServices {
    private final String moduleId;
    private final List<ModuleDependency> allowed;
    private final String modulePackage;
    private final ConcurrentHashMap<ServiceKey<?>, ServiceEntry> shared;

    ModuleServices(String moduleId, List<ModuleDependency> allowed, String modulePackage,
                   ConcurrentHashMap<ServiceKey<?>, ServiceEntry> shared) {
        this.moduleId = moduleId;
        this.allowed = List.copyOf(allowed);
        this.modulePackage = modulePackage;
        this.shared = shared;
    }

    public <T> void publish(Class<T> type, T implementation) {
        Objects.requireNonNull(type);
        Objects.requireNonNull(implementation);
        if (!type.isInstance(implementation))
            throw new IllegalArgumentException("Service implementation does not match " + type);
        if (!type.isInterface() || !Modifier.isPublic(type.getModifiers()))
            throw new ModulithException("Published contract must be a public interface: " + type.getName());

        ModuleApi legacy = type.getAnnotation(ModuleApi.class);
        NamedInterface named = type.getAnnotation(NamedInterface.class);
        if (named == null) named = type.getPackage().getAnnotation(NamedInterface.class);

        String apiName;
        if (named != null) apiName = named.value();
        else if (legacy != null) apiName = legacy.value();
        else if (type.getPackageName().equals(modulePackage)) apiName = "";
        else throw new ModulithException("Only module-root APIs or @NamedInterface public contracts may be published: "
                + type.getName() + " (module root: " + modulePackage + ")");

        if (named != null && apiName.isBlank())
            throw new ModulithException("@NamedInterface name must not be blank: " + type.getName());
        if (legacy != null && legacy.value().isBlank())
            throw new ModulithException("@ModuleApi name must not be blank: " + type.getName());

        if (shared.putIfAbsent(new ServiceKey<>(moduleId, type), new ServiceEntry(moduleId, apiName, implementation)) != null)
            throw new ModulithException("Service already published: " + type.getName());
    }

    public <T> T require(Class<T> type) {
        Objects.requireNonNull(type);
        var matching = shared.entrySet().stream().filter(e -> e.getKey().apiType().equals(type)).toList();
        var accessible = matching.stream().filter(e -> accessible(e.getValue())).toList();
        if (accessible.size() == 1) return type.cast(accessible.getFirst().getValue().service());
        if (accessible.size() > 1) throw new ModulithException("Ambiguous service: " + type.getName() + "; qualify by provider instance");
        if (!matching.isEmpty()) throw new ModuleDependencyException("Module '" + moduleId + "' may not access " + type.getName());
        throw new ModulithException("Missing service: " + type.getName());
    }

    public <T> T require(String providerId, Class<T> type) {
        return require(new ServiceKey<>(providerId, type));
    }

    public <T> T require(ServiceKey<T> key) {
        Objects.requireNonNull(key);
        ServiceEntry entry = shared.get(key);
        if (entry == null) throw new ModulithException("Missing service: " + key);
        if (!accessible(entry)) throw new ModuleDependencyException("Module '" + moduleId + "' may not access " + key);
        return key.apiType().cast(entry.service());
    }

    private boolean accessible(ServiceEntry entry) {
        return entry.owner().equals(moduleId) || allowed.stream().anyMatch(d -> d.allows(entry.owner(), entry.apiName()));
    }

    static record ServiceEntry(String owner, String apiName, Object service) { }
}
