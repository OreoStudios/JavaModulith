package dev.oreo.javamodulith.core;
/** Explicit reversible serialization for one event type. Keep codecs stable across deployments. */
public interface EventPayloadCodec<T> {
    Class<T> eventType();
    String encode(T event);
    T decode(String payload);
}
