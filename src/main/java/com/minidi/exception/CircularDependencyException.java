package com.minidi.exception;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Thrown when a direct or indirect cycle is detected in the component dependency graph.
 */
public class CircularDependencyException extends DependencyInjectionException {

    private final List<Class<?>> dependencyChain;

    public CircularDependencyException(List<Class<?>> dependencyChain) {
        super(buildMessage(dependencyChain));
        this.dependencyChain = dependencyChain == null
                ? List.of()
                : Collections.unmodifiableList(List.copyOf(dependencyChain));
    }

    public List<Class<?>> getDependencyChain() {
        return dependencyChain;
    }

    private static String buildMessage(List<Class<?>> chain) {
        if (chain == null || chain.isEmpty()) {
            return "Circular dependency detected.";
        }
        String formattedChain = chain.stream()
                .map(Class::getSimpleName)
                .collect(Collectors.joining(" -> "));
        return "Circular dependency detected: " + formattedChain;
    }
}
