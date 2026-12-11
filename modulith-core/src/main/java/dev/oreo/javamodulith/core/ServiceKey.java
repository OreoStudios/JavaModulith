package dev.oreo.javamodulith.core;
import java.util.Objects;
/** Identifies an API publication by runtime provider instance and interface type. */
public record ServiceKey<T>(String providerId, Class<T> apiType) {
    public ServiceKey {
        Objects.requireNonNull(providerId);
        Objects.requireNonNull(apiType);
        if (providerId.isBlank()) throw new IllegalArgumentException("Blank provider ID");
    }
}
