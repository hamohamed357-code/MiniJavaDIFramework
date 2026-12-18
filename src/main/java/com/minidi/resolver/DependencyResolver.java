package com.minidi.resolver;

import com.minidi.annotation.Qualifier;
import com.minidi.exception.AmbiguousDependencyException;
import com.minidi.exception.ComponentNotFoundException;
import com.minidi.exception.InvalidComponentException;
import com.minidi.registry.ComponentRegistry;

import java.lang.annotation.Annotation;
import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.util.Objects;
import java.util.function.Function;

/**
 * Inspects constructor, field, and method dependencies and resolves them using the {@link ComponentRegistry}
 * and a component instance provider.
 */
public class DependencyResolver {

    private final ComponentRegistry registry;

    public DependencyResolver(ComponentRegistry registry) {
        this.registry = Objects.requireNonNull(registry, "ComponentRegistry must not be null");
    }

    /**
     * Resolves a requested component or interface type to its registered concrete implementation class.
     */
    public Class<?> resolveType(Class<?> requestedType) {
        return registry.resolveImplementation(requestedType);
    }

    /**
     * Resolves a requested component or interface type narrowed by an optional qualifier name.
     */
    public Class<?> resolveType(Class<?> requestedType, String qualifier) {
        return registry.resolveImplementation(requestedType, qualifier);
    }

    /**
     * Resolves a dependency type required by a specific dependent component, enriching errors with context.
     */
    public Class<?> resolveDependencyType(Class<?> dependencyType, Class<?> dependentComponent) {
        return resolveDependencyType(dependencyType, null, dependentComponent);
    }

    /**
     * Resolves a dependency type with an optional qualifier required by a specific dependent component.
     */
    public Class<?> resolveDependencyType(
            Class<?> dependencyType,
            String qualifier,
            Class<?> dependentComponent) {
        if (dependencyType == null) {
            throw new InvalidComponentException(dependentComponent, "Dependency parameter type must not be null.");
        }
        try {
            return registry.resolveImplementation(dependencyType, qualifier);
        } catch (ComponentNotFoundException ex) {
            if (qualifier != null && !qualifier.isBlank()) {
                throw new ComponentNotFoundException(
                        "No registered component found for dependency type " + dependencyType.getName()
                                + " with qualifier '" + qualifier.trim() + "' required by "
                                + (dependentComponent != null ? dependentComponent.getName() : "<null>"),
                        dependencyType);
            }
            throw new ComponentNotFoundException(dependencyType, dependentComponent);
        } catch (AmbiguousDependencyException ex) {
            throw new AmbiguousDependencyException(ex.getRequestedType(), ex.getCandidates(), dependentComponent);
        }
    }

    /**
     * Resolves all constructor parameter instances for the given component constructor.
     */
    public Object[] resolveConstructorDependencies(
            Class<?> componentClass,
            Constructor<?> constructor,
            Function<Class<?>, Object> dependencyProvider) {
        return resolveExecutableDependencies(componentClass, constructor, null, dependencyProvider);
    }

    /**
     * Resolves all parameter instances for an {@code @Inject}-annotated method.
     */
    public Object[] resolveMethodDependencies(
            Class<?> componentClass,
            Method method,
            Function<Class<?>, Object> dependencyProvider) {
        if (method == null) {
            throw new InvalidComponentException(componentClass, "Method must not be null.");
        }
        Qualifier methodQualifier = method.getAnnotation(Qualifier.class);
        String defaultQualifier = methodQualifier != null ? methodQualifier.value() : null;
        return resolveExecutableDependencies(componentClass, method, defaultQualifier, dependencyProvider);
    }

    /**
     * Resolves the dependency instance for an {@code @Inject}-annotated field.
     */
    public Object resolveFieldDependency(
            Class<?> componentClass,
            Field field,
            Function<Class<?>, Object> dependencyProvider) {
        if (componentClass == null || field == null || dependencyProvider == null) {
            throw new InvalidComponentException("Component class, field, and dependency provider must not be null.");
        }
        Qualifier qualifier = field.getAnnotation(Qualifier.class);
        String qualifierName = qualifier != null ? qualifier.value() : null;
        Class<?> resolvedType = resolveDependencyType(field.getType(), qualifierName, componentClass);
        return dependencyProvider.apply(resolvedType);
    }

    private Object[] resolveExecutableDependencies(
            Class<?> componentClass,
            Executable executable,
            String fallbackMethodQualifier,
            Function<Class<?>, Object> dependencyProvider) {
        if (componentClass == null || executable == null || dependencyProvider == null) {
            throw new InvalidComponentException("Component class, executable, and dependency provider must not be null.");
        }

        Class<?>[] parameterTypes = executable.getParameterTypes();
        if (parameterTypes.length == 0) {
            return new Object[0];
        }

        String[] qualifiers = extractParameterQualifiers(executable, parameterTypes.length, fallbackMethodQualifier);
        Object[] resolvedArguments = new Object[parameterTypes.length];
        for (int i = 0; i < parameterTypes.length; i++) {
            Class<?> resolvedDependencyType =
                    resolveDependencyType(parameterTypes[i], qualifiers[i], componentClass);
            resolvedArguments[i] = dependencyProvider.apply(resolvedDependencyType);
        }
        return resolvedArguments;
    }

    private String[] extractParameterQualifiers(
            Executable executable,
            int parameterCount,
            String fallbackMethodQualifier) {
        String[] qualifiers = new String[parameterCount];
        Parameter[] parameters = executable.getParameters();
        Annotation[][] paramAnnotations = executable.getParameterAnnotations();

        // Non-static inner class constructors can have fewer parameterAnnotations entries than parameterTypes
        // because the implicit enclosing-instance parameter may not carry runtime parameter annotations.
        int annotationOffset = parameterCount - paramAnnotations.length;

        for (int i = 0; i < parameterCount; i++) {
            String found = null;
            if (parameters.length == parameterCount) {
                Qualifier q = parameters[i].getAnnotation(Qualifier.class);
                if (q != null) {
                    found = q.value();
                }
            }
            if (found == null && i >= annotationOffset) {
                int annIdx = i - annotationOffset;
                for (Annotation annotation : paramAnnotations[annIdx]) {
                    if (annotation instanceof Qualifier q) {
                        found = q.value();
                        break;
                    }
                }
            }
            if (found == null && parameterCount == 1 && fallbackMethodQualifier != null) {
                found = fallbackMethodQualifier;
            }
            qualifiers[i] = found;
        }
        return qualifiers;
    }
}
