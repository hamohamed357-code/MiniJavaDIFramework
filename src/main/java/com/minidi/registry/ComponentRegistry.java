package com.minidi.registry;

import com.minidi.annotation.Component;
import com.minidi.annotation.Eager;
import com.minidi.annotation.Qualifier;
import com.minidi.annotation.Scope;
import com.minidi.annotation.ScopeType;
import com.minidi.exception.AmbiguousDependencyException;
import com.minidi.exception.ComponentNotFoundException;
import com.minidi.exception.InvalidComponentException;

import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Thread-safe registry that tracks discovered {@link Component} classes, component scopes/qualifiers,
 * and resolves types to concrete implementations.
 */
public class ComponentRegistry {

    private static final Logger LOGGER = Logger.getLogger(ComponentRegistry.class.getName());

    private final Set<Class<?>> registeredComponents = new CopyOnWriteArraySet<>();

    /**
     * Registers a single component class. Duplicate registrations of the same class are ignored.
     *
     * @param componentClass the concrete class annotated with {@link Component}
     * @return {@code true} if the component was newly registered, {@code false} if already present
     */
    public boolean register(Class<?> componentClass) {
        validateComponentClass(componentClass);
        boolean added = registeredComponents.add(componentClass);
        if (added) {
            LOGGER.log(Level.FINE, "Registered component: {0}", componentClass.getName());
        } else {
            LOGGER.log(Level.FINE, "Component already registered, skipping duplicate: {0}", componentClass.getName());
        }
        return added;
    }

    /**
     * Registers all component classes in the provided collection.
     *
     * @param componentClasses collection of component classes
     */
    public void registerAll(Collection<Class<?>> componentClasses) {
        if (componentClasses == null) {
            throw new InvalidComponentException("Component class collection must not be null.");
        }
        for (Class<?> componentClass : componentClasses) {
            register(componentClass);
        }
    }

    /**
     * Checks whether the given exact class is registered.
     */
    public boolean contains(Class<?> componentClass) {
        return componentClass != null && registeredComponents.contains(componentClass);
    }

    /**
     * Returns an unmodifiable snapshot of all registered component classes.
     */
    public Set<Class<?>> getRegisteredComponents() {
        return Collections.unmodifiableSet(new LinkedHashSet<>(registeredComponents));
    }

    /**
     * Returns the number of registered components.
     */
    public int size() {
        return registeredComponents.size();
    }

    /**
     * Clears all registered components.
     */
    public void clear() {
        registeredComponents.clear();
    }

    /**
     * Returns the declared scope for a component class ({@link ScopeType#SINGLETON} by default).
     */
    public ScopeType getScope(Class<?> componentClass) {
        if (componentClass == null) {
            return ScopeType.SINGLETON;
        }
        Scope scope = componentClass.getAnnotation(Scope.class);
        return scope != null && scope.value() != null ? scope.value() : ScopeType.SINGLETON;
    }

    /**
     * Returns whether a component is singleton-scoped and annotated with {@link Eager}.
     */
    public boolean isEagerSingleton(Class<?> componentClass) {
        return componentClass != null
                && getScope(componentClass) == ScopeType.SINGLETON
                && componentClass.isAnnotationPresent(Eager.class);
    }

    /**
     * Extracts the effective qualifier name declared via {@link Qualifier} or {@link Component#value()}.
     */
    public Optional<String> getQualifierName(Class<?> componentClass) {
        if (componentClass == null) {
            return Optional.empty();
        }
        Qualifier qualifier = componentClass.getAnnotation(Qualifier.class);
        Component component = componentClass.getAnnotation(Component.class);

        String qualifierValue = qualifier != null ? qualifier.value().trim() : "";
        String componentValue = component != null ? component.value().trim() : "";

        if (!qualifierValue.isEmpty() && !componentValue.isEmpty() && !qualifierValue.equals(componentValue)) {
            throw new InvalidComponentException(
                    componentClass,
                    "Conflicting component names between @Component(\"" + componentValue
                            + "\") and @Qualifier(\"" + qualifierValue + "\").");
        }
        if (!qualifierValue.isEmpty()) {
            return Optional.of(qualifierValue);
        }
        if (!componentValue.isEmpty()) {
            return Optional.of(componentValue);
        }
        return Optional.empty();
    }

    /**
     * Resolves a requested class or interface type to a unique registered concrete component class.
     */
    public Class<?> resolveImplementation(Class<?> requestedType) {
        return resolveImplementation(requestedType, null);
    }

    /**
     * Resolves a requested class or interface type, optionally narrowed by a qualifier name,
     * to a unique registered concrete component class.
     *
     * @param requestedType the requested concrete type, abstract class, or interface
     * @param qualifier     optional qualifier name (blank or null for unqualified lookup)
     * @return the unique registered concrete component class
     */
    public Class<?> resolveImplementation(Class<?> requestedType, String qualifier) {
        if (requestedType == null) {
            throw new InvalidComponentException("Requested component type must not be null.");
        }

        String normalizedQualifier = qualifier == null ? "" : qualifier.trim();
        boolean hasQualifier = !normalizedQualifier.isEmpty();

        if (!hasQualifier
                && !requestedType.isInterface()
                && !Modifier.isAbstract(requestedType.getModifiers())
                && registeredComponents.contains(requestedType)) {
            return requestedType;
        }

        List<Class<?>> candidates = new ArrayList<>();
        for (Class<?> candidate : registeredComponents) {
            if (!requestedType.isAssignableFrom(candidate)) {
                continue;
            }
            if (hasQualifier) {
                Optional<String> candidateName = getQualifierName(candidate);
                if (candidateName.isPresent() && candidateName.get().equals(normalizedQualifier)) {
                    candidates.add(candidate);
                }
            } else {
                candidates.add(candidate);
            }
        }

        if (candidates.isEmpty()) {
            if (hasQualifier) {
                throw new ComponentNotFoundException(
                        "No registered component found for type " + requestedType.getName()
                                + " with qualifier '" + normalizedQualifier + "'",
                        requestedType);
            }
            throw new ComponentNotFoundException(requestedType);
        }
        if (candidates.size() > 1) {
            throw new AmbiguousDependencyException(requestedType, candidates);
        }
        return candidates.get(0);
    }

    private void validateComponentClass(Class<?> componentClass) {
        if (componentClass == null) {
            throw new InvalidComponentException("Component class must not be null.");
        }
        if (componentClass.isInterface()) {
            throw new InvalidComponentException(componentClass, "Interfaces cannot be registered as components.");
        }
        if (Modifier.isAbstract(componentClass.getModifiers())) {
            throw new InvalidComponentException(componentClass, "Abstract classes cannot be registered as components.");
        }
        if (componentClass.isAnnotation() || componentClass.isEnum() || componentClass.isArray() || componentClass.isPrimitive()) {
            throw new InvalidComponentException(componentClass, "Type is not a concrete instantiable class.");
        }
        if (componentClass.isLocalClass() || componentClass.isAnonymousClass()) {
            throw new InvalidComponentException(componentClass,
                    "Local or anonymous classes cannot be registered as components.");
        }
        if (componentClass.isMemberClass() && !Modifier.isStatic(componentClass.getModifiers())) {
            Class<?> enclosing = componentClass.getEnclosingClass();
            if (enclosing == null || !enclosing.isAnnotationPresent(Component.class)) {
                throw new InvalidComponentException(componentClass,
                        "Non-static inner classes can only be registered if their enclosing class is also a @Component.");
            }
        }
        if (!componentClass.isAnnotationPresent(Component.class)) {
            throw new InvalidComponentException(componentClass, "Class must be annotated with @Component.");
        }
        // Validate non-conflicting @Component / @Qualifier values early
        getQualifierName(componentClass);
    }
}
