package com.minidi.exception;

/**
 * Thrown when a component class violates framework rules (e.g., invalid constructors or lifecycle methods).
 */
public class InvalidComponentException extends DependencyInjectionException {

    private final Class<?> componentType;

    public InvalidComponentException(String message) {
        super(message);
        this.componentType = null;
    }

    public InvalidComponentException(Class<?> componentType, String message) {
        super("Invalid component " + (componentType != null ? componentType.getName() : "<null>") + ": " + message);
        this.componentType = componentType;
    }

    public InvalidComponentException(Class<?> componentType, String message, Throwable cause) {
        super("Invalid component " + (componentType != null ? componentType.getName() : "<null>") + ": " + message, cause);
        this.componentType = componentType;
    }

    public Class<?> getComponentType() {
        return componentType;
    }
}
