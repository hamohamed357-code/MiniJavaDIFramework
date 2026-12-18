package com.minidi.container;

import com.minidi.annotation.ScopeType;
import com.minidi.exception.CircularDependencyException;
import com.minidi.exception.DependencyInjectionException;
import com.minidi.exception.InvalidComponentException;
import com.minidi.factory.ObjectFactory;
import com.minidi.lifecycle.LifecycleManager;
import com.minidi.registry.ComponentRegistry;
import com.minidi.resolver.DependencyResolver;
import com.minidi.scanner.ComponentScanner;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.ReentrantLock;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Central IoC container coordinating component scanning, registration, dependency resolution,
 * singleton and prototype scopes, qualifier disambiguation, cycle detection, and lifecycle management.
 */
public class DependencyInjectionContainer implements AutoCloseable {

    private static final Logger LOGGER = Logger.getLogger(DependencyInjectionContainer.class.getName());

    private final ComponentScanner scanner;
    private final ComponentRegistry registry;
    private final DependencyResolver resolver;
    private final ObjectFactory objectFactory;
    private final LifecycleManager lifecycleManager;

    private final ConcurrentMap<Class<?>, Object> singletons = new ConcurrentHashMap<>();
    private final ReentrantLock creationLock = new ReentrantLock();
    private final List<Class<?>> resolutionStack = new ArrayList<>();

    private final AtomicBoolean initialized = new AtomicBoolean(false);
    private final AtomicBoolean closed = new AtomicBoolean(false);

    public DependencyInjectionContainer() {
        this.scanner = new ComponentScanner();
        this.registry = new ComponentRegistry();
        this.resolver = new DependencyResolver(this.registry);
        this.objectFactory = new ObjectFactory();
        this.lifecycleManager = new LifecycleManager();
    }

    /**
     * Scans one or more packages recursively for {@code @Component} classes and registers them.
     */
    public void scan(String... basePackages) {
        ensureOpen();
        Set<Class<?>> discovered = scanner.scan(basePackages);
        registry.registerAll(discovered);
        LOGGER.log(Level.INFO, "Scanned package(s) [{0}] and registered {1} total component(s).",
                new Object[]{String.join(", ", basePackages), registry.size()});
    }

    /**
     * Explicitly registers one or more {@code @Component}-annotated classes.
     */
    public void register(Class<?>... componentClasses) {
        ensureOpen();
        if (componentClasses == null) {
            throw new InvalidComponentException("Component classes array must not be null.");
        }
        for (Class<?> componentClass : componentClasses) {
            registry.register(componentClass);
        }
    }

    /**
     * Initializes the container and eagerly instantiates any singleton components annotated with {@code @Eager}.
     */
    public void initialize() {
        initialize(false);
    }

    /**
     * Initializes the container and optionally pre-instantiates all registered singleton components.
     *
     * @param eagerAllSingletons {@code true} to instantiate all registered singletons immediately,
     *                           {@code false} to instantiate only {@code @Eager} singletons now and
     *                           create remaining singletons lazily on first request
     */
    public void initialize(boolean eagerAllSingletons) {
        ensureOpen();
        if (initialized.compareAndSet(false, true)) {
            LOGGER.log(Level.INFO, "DependencyInjectionContainer initialized with {0} registered component(s).",
                    registry.size());
        }
        for (Class<?> componentClass : registry.getRegisteredComponents()) {
            boolean shouldPreInstantiate = eagerAllSingletons
                    ? registry.getScope(componentClass) == ScopeType.SINGLETON
                    : registry.isEagerSingleton(componentClass);
            if (shouldPreInstantiate) {
                getComponent(componentClass);
            }
        }
    }

    /**
     * Retrieves or creates an instance matching {@code componentType}.
     */
    public <T> T getComponent(Class<T> componentType) {
        return getComponent(componentType, null);
    }

    /**
     * Retrieves or creates an instance matching {@code componentType} and optional qualifier name.
     */
    public <T> T getComponent(Class<T> componentType, String qualifier) {
        ensureOpen();
        if (componentType == null) {
            throw new InvalidComponentException("Requested component type must not be null.");
        }

        Class<?> implementationType = resolver.resolveType(componentType, qualifier);
        ScopeType scope = registry.getScope(implementationType);

        if (scope == ScopeType.SINGLETON) {
            Object existing = singletons.get(implementationType);
            if (existing != null) {
                return componentType.cast(existing);
            }
        }

        creationLock.lock();
        try {
            ensureOpen();

            if (scope == ScopeType.SINGLETON) {
                Object existing = singletons.get(implementationType);
                if (existing != null) {
                    return componentType.cast(existing);
                }
            }

            int cycleStart = resolutionStack.indexOf(implementationType);
            if (cycleStart >= 0) {
                List<Class<?>> cycle = new ArrayList<>(resolutionStack.subList(cycleStart, resolutionStack.size()));
                cycle.add(implementationType);
                throw new CircularDependencyException(cycle);
            }

            resolutionStack.add(implementationType);
            try {
                Object instance = objectFactory.createInstance(implementationType, resolver, this::getComponent);
                objectFactory.injectMembers(instance, resolver, this::getComponent);

                boolean isSingleton = scope == ScopeType.SINGLETON;
                lifecycleManager.initializeComponent(instance, isSingleton);

                if (isSingleton) {
                    singletons.put(implementationType, instance);
                    LOGGER.log(Level.FINE, "Created and cached singleton component: {0}", implementationType.getName());
                } else {
                    LOGGER.log(Level.FINE, "Created prototype component instance: {0}", implementationType.getName());
                }
                return componentType.cast(instance);
            } finally {
                resolutionStack.remove(resolutionStack.size() - 1);
            }
        } finally {
            creationLock.unlock();
        }
    }

    /**
     * Returns whether the exact component class is registered in this container.
     */
    public boolean containsComponent(Class<?> componentType) {
        ensureOpen();
        return registry.contains(componentType);
    }

    /**
     * Returns an unmodifiable snapshot of all registered component classes.
     */
    public Set<Class<?>> getRegisteredComponents() {
        ensureOpen();
        return registry.getRegisteredComponents();
    }

    /**
     * Returns {@code true} if {@link #initialize()} has been called.
     */
    public boolean isInitialized() {
        return initialized.get();
    }

    /**
     * Returns {@code true} if the container has been shut down via {@link #close()}.
     */
    public boolean isClosed() {
        return closed.get();
    }

    /**
     * Shuts down the container, invoking {@code @PreDestroy} hooks in reverse initialization order
     * and releasing all managed singleton references.
     */
    @Override
    public void close() {
        if (!closed.compareAndSet(false, true)) {
            return;
        }

        creationLock.lock();
        try {
            LOGGER.log(Level.INFO, "Shutting down DependencyInjectionContainer...");
            lifecycleManager.shutdown();
            singletons.clear();
            registry.clear();
            LOGGER.log(Level.INFO, "DependencyInjectionContainer shut down.");
        } finally {
            creationLock.unlock();
        }
    }

    private void ensureOpen() {
        if (closed.get()) {
            throw new DependencyInjectionException(
                    "DependencyInjectionContainer has been closed and can no longer accept requests.");
        }
    }
}
