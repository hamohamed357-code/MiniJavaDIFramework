package com.minidi.exception;

/**
 * Thrown when a managed component fails during reflective construction or lifecycle execution.
 */
public class ComponentInstantiationException extends DependencyInjectionException {

    private final Class<?> componentType;

    public ComponentInstantiationException(Class<?> componentType, String message) {
        super("Failed to instantiate component " + describe(componentType) + ": " + message);
        this.componentType = componentType;
    }

    public ComponentInstantiationException(Class<?> componentType, String message, Throwable cause) {
        super("Failed to instantiate component " + describe(componentType) + ": " + message, cause);
        this.componentType = componentType;
    }

    public Class<?> getComponentType() {
        return componentType;
    }

    private static String describe(Class<?> type) {
        return type != null ? type.getName() : "<null>";
    }
}
