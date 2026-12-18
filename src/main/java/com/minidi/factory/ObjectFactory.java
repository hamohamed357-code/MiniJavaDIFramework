package com.minidi.factory;

import com.minidi.annotation.Inject;
import com.minidi.exception.ComponentInstantiationException;
import com.minidi.exception.DependencyInjectionException;
import com.minidi.exception.InvalidComponentException;
import com.minidi.resolver.DependencyResolver;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InaccessibleObjectException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;

/**
 * Reflectively selects the injection constructor, instantiates managed components,
 * and populates {@code @Inject} fields and setter/injector methods.
 */
public class ObjectFactory {

    /**
     * Selects the single constructor to use for dependency injection on the given component class.
     */
    @SuppressWarnings("unchecked")
    public <T> Constructor<T> selectConstructor(Class<T> componentClass) {
        if (componentClass == null) {
            throw new InvalidComponentException("Component class must not be null.");
        }
        if (componentClass.isInterface() || Modifier.isAbstract(componentClass.getModifiers())) {
            throw new InvalidComponentException(componentClass, "Cannot select constructor on interface or abstract class.");
        }

        Constructor<?>[] declared = componentClass.getDeclaredConstructors();
        List<Constructor<?>> nonSynthetic = new ArrayList<>();
        List<Constructor<?>> injectAnnotated = new ArrayList<>();

        for (Constructor<?> constructor : declared) {
            if (constructor.isSynthetic()) {
                continue;
            }
            nonSynthetic.add(constructor);
            if (constructor.isAnnotationPresent(Inject.class)) {
                injectAnnotated.add(constructor);
            }
        }

        if (injectAnnotated.size() > 1) {
            throw new InvalidComponentException(
                    componentClass,
                    "Multiple constructors are annotated with @Inject (" + injectAnnotated.size()
                            + "). Exactly one @Inject constructor is allowed.");
        }

        if (injectAnnotated.size() == 1) {
            return (Constructor<T>) injectAnnotated.get(0);
        }

        if (nonSynthetic.size() == 1) {
            return (Constructor<T>) nonSynthetic.get(0);
        }

        if (nonSynthetic.isEmpty()) {
            throw new InvalidComponentException(componentClass, "No usable constructors found.");
        }

        throw new InvalidComponentException(
                componentClass,
                "Multiple constructors (" + nonSynthetic.size()
                        + ") declared without @Inject. Annotate exactly one constructor with @Inject.");
    }

    /**
     * Creates a new instance of {@code componentClass} by resolving and injecting its constructor dependencies.
     */
    public <T> T createInstance(
            Class<T> componentClass,
            DependencyResolver resolver,
            Function<Class<?>, Object> dependencyProvider) {
        if (resolver == null || dependencyProvider == null) {
            throw new InvalidComponentException(componentClass, "Resolver and dependency provider must not be null.");
        }

        Constructor<T> constructor = selectConstructor(componentClass);
        Object[] dependencies = resolver.resolveConstructorDependencies(componentClass, constructor, dependencyProvider);

        try {
            constructor.setAccessible(true);
            return constructor.newInstance(dependencies);
        } catch (DependencyInjectionException ex) {
            throw ex;
        } catch (InvocationTargetException ex) {
            Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
            throw new ComponentInstantiationException(
                    componentClass,
                    "Constructor threw an exception: " + cause.getMessage(),
                    cause);
        } catch (InstantiationException | IllegalAccessException | IllegalArgumentException
                 | SecurityException | InaccessibleObjectException ex) {
            throw new ComponentInstantiationException(
                    componentClass,
                    "Unable to invoke constructor reflectively: " + ex.getMessage(),
                    ex);
        }
    }

    /**
     * Injects {@code @Inject}-annotated fields and methods on an already-constructed instance.
     */
    public void injectMembers(
            Object instance,
            DependencyResolver resolver,
            Function<Class<?>, Object> dependencyProvider) {
        if (instance == null || resolver == null || dependencyProvider == null) {
            throw new InvalidComponentException("Instance, resolver, and dependency provider must not be null.");
        }

        Class<?> componentClass = instance.getClass();
        List<Class<?>> hierarchy = collectClassHierarchyTopDown(componentClass);

        for (Class<?> clazz : hierarchy) {
            injectFieldsOnClass(instance, componentClass, clazz, resolver, dependencyProvider);
        }
        for (Class<?> clazz : hierarchy) {
            injectMethodsOnClass(instance, componentClass, clazz, resolver, dependencyProvider);
        }
    }

    private void injectFieldsOnClass(
            Object instance,
            Class<?> componentClass,
            Class<?> declaringClass,
            DependencyResolver resolver,
            Function<Class<?>, Object> dependencyProvider) {
        for (Field field : declaringClass.getDeclaredFields()) {
            if (field.isSynthetic() || !field.isAnnotationPresent(Inject.class)) {
                continue;
            }
            if (Modifier.isStatic(field.getModifiers())) {
                throw new InvalidComponentException(
                        componentClass,
                        "Field '" + field.getName() + "' annotated with @Inject must not be static.");
            }
            if (Modifier.isFinal(field.getModifiers())) {
                throw new InvalidComponentException(
                        componentClass,
                        "Field '" + field.getName() + "' annotated with @Inject must not be final.");
            }
            Object dependency = resolver.resolveFieldDependency(componentClass, field, dependencyProvider);
            try {
                field.setAccessible(true);
                field.set(instance, dependency);
            } catch (IllegalAccessException | IllegalArgumentException | SecurityException | InaccessibleObjectException ex) {
                throw new ComponentInstantiationException(
                        componentClass,
                        "Unable to inject @Inject field '" + field.getName() + "': " + ex.getMessage(),
                        ex);
            }
        }
    }

    private void injectMethodsOnClass(
            Object instance,
            Class<?> componentClass,
            Class<?> declaringClass,
            DependencyResolver resolver,
            Function<Class<?>, Object> dependencyProvider) {
        for (Method method : declaringClass.getDeclaredMethods()) {
            if (method.isSynthetic() || !method.isAnnotationPresent(Inject.class)) {
                continue;
            }
            if (Modifier.isStatic(method.getModifiers())) {
                throw new InvalidComponentException(
                        componentClass,
                        "Method '" + method.getName() + "' annotated with @Inject must not be static.");
            }
            Object[] args = resolver.resolveMethodDependencies(componentClass, method, dependencyProvider);
            try {
                method.setAccessible(true);
                method.invoke(instance, args);
            } catch (InvocationTargetException ex) {
                Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                throw new ComponentInstantiationException(
                        componentClass,
                        "@Inject method '" + method.getName() + "' threw an exception: " + cause.getMessage(),
                        cause);
            } catch (IllegalAccessException | IllegalArgumentException | SecurityException | InaccessibleObjectException ex) {
                throw new ComponentInstantiationException(
                        componentClass,
                        "Unable to invoke @Inject method '" + method.getName() + "': " + ex.getMessage(),
                        ex);
            }
        }
    }

    private List<Class<?>> collectClassHierarchyTopDown(Class<?> leafClass) {
        List<Class<?>> hierarchy = new ArrayList<>();
        Class<?> current = leafClass;
        while (current != null && current != Object.class) {
            hierarchy.add(current);
            current = current.getSuperclass();
        }
        Collections.reverse(hierarchy);
        return hierarchy;
    }
}
