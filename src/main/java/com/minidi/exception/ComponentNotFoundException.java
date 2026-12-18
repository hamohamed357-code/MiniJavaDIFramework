package com.minidi.exception;

/**
 * Thrown when a requested component or required dependency type has no registered implementation.
 */
public class ComponentNotFoundException extends DependencyInjectionException {

    private final Class<?> missingType;

    public ComponentNotFoundException(Class<?> missingType) {
        super("No registered component found for type: " + describeType(missingType));
        this.missingType = missingType;
    }

    public ComponentNotFoundException(Class<?> missingType, Class<?> dependentComponent) {
        super("No registered component found for dependency type "
                + describeType(missingType)
                + " required by "
                + describeType(dependentComponent));
        this.missingType = missingType;
    }

    public ComponentNotFoundException(String message, Class<?> missingType) {
        super(message);
        this.missingType = missingType;
    }

    public Class<?> getMissingType() {
        return missingType;
    }

    private static String describeType(Class<?> type) {
        return type != null ? type.getName() : "<null>";
    }
}
