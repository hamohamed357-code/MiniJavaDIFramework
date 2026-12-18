package com.minidi.lifecycle;

import com.minidi.annotation.PostConstruct;
import com.minidi.annotation.PreDestroy;
import com.minidi.exception.ComponentInstantiationException;
import com.minidi.exception.InvalidComponentException;

import java.lang.annotation.Annotation;
import java.lang.reflect.InaccessibleObjectException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Manages {@link PostConstruct} initialization and {@link PreDestroy} shutdown hooks
 * in deterministic initialization and reverse-initialization order.
 */
public class LifecycleManager {

    private static final Logger LOGGER = Logger.getLogger(LifecycleManager.class.getName());

    private final List<Object> initializedComponents = new ArrayList<>();
    private final Set<Object> initializedInstances = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Set<Object> destroyedInstances = Collections.newSetFromMap(new IdentityHashMap<>());

    /**
     * Validates all {@link PostConstruct} and {@link PreDestroy} method signatures on the given class.
     */
    public void validateLifecycleMethods(Class<?> componentClass) {
        if (componentClass == null) {
            throw new InvalidComponentException("Component class must not be null.");
        }
        for (Class<?> current : collectClassHierarchyTopDown(componentClass)) {
            for (Method method : current.getDeclaredMethods()) {
                if (method.isAnnotationPresent(PostConstruct.class)) {
                    validateMethodSignature(componentClass, method, PostConstruct.class);
                }
                if (method.isAnnotationPresent(PreDestroy.class)) {
                    validateMethodSignature(componentClass, method, PreDestroy.class);
                }
            }
        }
    }

    /**
     * Executes {@link PostConstruct} methods once and registers the instance for {@link PreDestroy} shutdown.
     */
    public synchronized void initializeComponent(Object instance) {
        initializeComponent(instance, true);
    }

    /**
     * Executes {@link PostConstruct} methods on the component instance.
     *
     * @param instance            the newly constructed and injected component instance
     * @param registerForShutdown {@code true} for singleton instances managed until container shutdown,
     *                            {@code false} for prototype instances (not retained by the container)
     */
    public synchronized void initializeComponent(Object instance, boolean registerForShutdown) {
        if (instance == null) {
            throw new InvalidComponentException("Cannot initialize null component instance.");
        }
        if (registerForShutdown && initializedInstances.contains(instance)) {
            return;
        }

        Class<?> componentClass = instance.getClass();
        validateLifecycleMethods(componentClass);

        List<Method> postConstructMethods = findLifecycleMethods(componentClass, PostConstruct.class, true);
        for (Method method : postConstructMethods) {
            invokePostConstruct(instance, componentClass, method);
        }

        if (registerForShutdown) {
            initializedInstances.add(instance);
            initializedComponents.add(instance);
        }
    }

    /**
     * Executes {@link PreDestroy} methods on all tracked singleton components in reverse initialization order.
     */
    public synchronized void shutdown() {
        for (int i = initializedComponents.size() - 1; i >= 0; i--) {
            Object instance = initializedComponents.get(i);
            if (!destroyedInstances.add(instance)) {
                continue;
            }
            Class<?> componentClass = instance.getClass();
            List<Method> preDestroyMethods = findLifecycleMethods(componentClass, PreDestroy.class, false);
            for (Method method : preDestroyMethods) {
                invokePreDestroySafely(instance, componentClass, method);
            }
        }
        initializedComponents.clear();
        initializedInstances.clear();
        destroyedInstances.clear();
    }

    /**
     * Returns an unmodifiable snapshot of initialized singleton components in initialization order.
     */
    public synchronized List<Object> getInitializedComponents() {
        return List.copyOf(initializedComponents);
    }

    private void invokePostConstruct(Object instance, Class<?> componentClass, Method method) {
        try {
            method.setAccessible(true);
            method.invoke(instance);
        } catch (InvocationTargetException ex) {
            Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
            LOGGER.log(Level.SEVERE,
                    "Error executing @PostConstruct method {0}.{1}: {2}",
                    new Object[]{componentClass.getName(), method.getName(), cause.getMessage()});
            throw new ComponentInstantiationException(
                    componentClass,
                    "@PostConstruct method '" + method.getName() + "' failed: " + cause.getMessage(),
                    cause);
        } catch (IllegalAccessException | IllegalArgumentException | SecurityException | InaccessibleObjectException ex) {
            LOGGER.log(Level.SEVERE,
                    "Failed to access @PostConstruct method {0}.{1}: {2}",
                    new Object[]{componentClass.getName(), method.getName(), ex.getMessage()});
            throw new ComponentInstantiationException(
                    componentClass,
                    "Unable to invoke @PostConstruct method '" + method.getName() + "'",
                    ex);
        }
    }

    private void invokePreDestroySafely(Object instance, Class<?> componentClass, Method method) {
        try {
            method.setAccessible(true);
            method.invoke(instance);
        } catch (InvocationTargetException ex) {
            Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
            LOGGER.log(Level.SEVERE,
                    "Error executing @PreDestroy method " + componentClass.getName() + "." + method.getName(),
                    cause);
        } catch (Exception ex) {
            LOGGER.log(Level.SEVERE,
                    "Failed to invoke @PreDestroy method " + componentClass.getName() + "." + method.getName(),
                    ex);
        }
    }

    private void validateMethodSignature(
            Class<?> ownerClass,
            Method method,
            Class<? extends Annotation> annotationType) {
        if (Modifier.isStatic(method.getModifiers())) {
            throw new InvalidComponentException(
                    ownerClass,
                    "Lifecycle method '" + method.getName() + "' annotated with @"
                            + annotationType.getSimpleName() + " must not be static.");
        }
        if (method.getParameterCount() != 0) {
            throw new InvalidComponentException(
                    ownerClass,
                    "Lifecycle method '" + method.getName() + "' annotated with @"
                            + annotationType.getSimpleName() + " must not require parameters.");
        }
    }

    private List<Method> findLifecycleMethods(
            Class<?> componentClass,
            Class<? extends Annotation> annotationType,
            boolean superclassesFirst) {
        List<Class<?>> hierarchy = collectClassHierarchyTopDown(componentClass);
        if (!superclassesFirst) {
            Collections.reverse(hierarchy);
        }

        List<Method> result = new ArrayList<>();
        for (Class<?> clazz : hierarchy) {
            for (Method method : clazz.getDeclaredMethods()) {
                if (!method.isSynthetic() && method.isAnnotationPresent(annotationType)) {
                    validateMethodSignature(componentClass, method, annotationType);
                    result.add(method);
                }
            }
        }
        return result;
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
