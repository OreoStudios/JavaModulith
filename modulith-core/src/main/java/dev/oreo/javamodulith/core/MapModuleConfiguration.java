package dev.oreo.javamodulith.core;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** In-memory configuration for hosts, tests and custom persistence adapters. */
public class MapModuleConfiguration implements ModuleConfiguration {
    private final Map<String, Object> values = new ConcurrentHashMap<>();
    public MapModuleConfiguration() {}
    public MapModuleConfiguration(Map<String, ?> initial) { values.putAll(initial); }
    @Override public Object get(String key) { return values.get(key); }
    @Override public String getString(String key, String fallback) { Object v = get(key); return v == null ? fallback : v.toString(); }
    @Override public int getInt(String key, int fallback) { Object v = get(key); return v == null ? fallback : Integer.parseInt(v.toString()); }
    @Override public long getLong(String key, long fallback) { Object v = get(key); return v == null ? fallback : Long.parseLong(v.toString()); }
    @Override public double getDouble(String key, double fallback) { Object v = get(key); return v == null ? fallback : Double.parseDouble(v.toString()); }
    @Override public boolean getBoolean(String key, boolean fallback) {
        Object v = get(key);
        if (v == null) return fallback;
        if ("true".equalsIgnoreCase(v.toString())) return true;
        if ("false".equalsIgnoreCase(v.toString())) return false;
        throw new IllegalArgumentException("Invalid boolean for " + key);
    }
    @Override public List<String> getStringList(String key) {
        Object v = get(key);
        if (v == null) return List.of();
        if (!(v instanceof List<?> list) || list.stream().anyMatch(x -> !(x instanceof String)))
            throw new IllegalArgumentException("Expected list of strings for " + key);
        return list.stream().map(String.class::cast).toList();
    }
    @Override public void set(String key, Object value) {
        if (value == null) values.remove(key); else values.put(key, value);
    }
}
