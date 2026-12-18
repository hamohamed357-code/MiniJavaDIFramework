package com.minidi.exception;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Thrown when multiple registered components match a requested type without disambiguation.
 */
public class AmbiguousDependencyException extends DependencyInjectionException {

    private final Class<?> requestedType;
    private final List<Class<?>> candidates;

    public AmbiguousDependencyException(Class<?> requestedType, List<Class<?>> candidates) {
        super(buildMessage(requestedType, candidates, null));
        this.requestedType = requestedType;
        this.candidates = candidates == null
                ? List.of()
                : Collections.unmodifiableList(List.copyOf(candidates));
    }

    public AmbiguousDependencyException(
            Class<?> requestedType,
            List<Class<?>> candidates,
            Class<?> dependentComponent) {
        super(buildMessage(requestedType, candidates, dependentComponent));
        this.requestedType = requestedType;
        this.candidates = candidates == null
                ? List.of()
                : Collections.unmodifiableList(List.copyOf(candidates));
    }

    public Class<?> getRequestedType() {
        return requestedType;
    }

    public List<Class<?>> getCandidates() {
        return candidates;
    }

    private static String buildMessage(
            Class<?> requestedType,
            List<Class<?>> candidates,
            Class<?> dependentComponent) {
        String candidateNames = candidates == null ? "[]" : candidates.stream()
                .map(Class::getName)
                .collect(Collectors.joining(", "));
        String base = "Multiple components found for type "
                + (requestedType != null ? requestedType.getName() : "<null>")
                + ": [" + candidateNames + "]";
        if (dependentComponent != null) {
            return base + " while resolving dependency for " + dependentComponent.getName();
        }
        return base;
    }
}
