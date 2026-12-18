package com.minidi.container;

import com.minidi.annotation.Component;
import com.minidi.annotation.Eager;
import com.minidi.annotation.Inject;
import com.minidi.annotation.PostConstruct;
import com.minidi.annotation.PreDestroy;
import com.minidi.annotation.Qualifier;
import com.minidi.annotation.Scope;
import com.minidi.annotation.ScopeType;
import com.minidi.exception.AmbiguousDependencyException;
import com.minidi.exception.CircularDependencyException;
import com.minidi.exception.ComponentNotFoundException;
import com.minidi.exception.DependencyInjectionException;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DependencyInjectionContainerTest {

    // --- Deep dependency chain fixtures ---

    @Component
    static class Level3Repository {
    }

    @Component
    static class Level2Service {
        final Level3Repository repository;

        @Inject
        Level2Service(Level3Repository repository) {
            this.repository = repository;
        }
    }

    @Component
    static class Level1Controller {
        final Level2Service service;

        @Inject
        Level1Controller(Level2Service service) {
            this.service = service;
        }
    }

    // --- Multi-dependency + interface + qualifier resolution fixtures ---

    interface StorageEngine {
        String name();
    }

    @Component("memory")
    static class InMemoryStorage implements StorageEngine {
        @Override
        public String name() {
            return "in-memory";
        }
    }

    @Component
    @Qualifier("s3")
    static class S3Storage implements StorageEngine {
        @Override
        public String name() {
            return "s3";
        }
    }

    @Component
    static class MetricsCollector {
    }

    @Component
    static class DocumentService {
        final StorageEngine storageEngine;
        final MetricsCollector metrics;

        @Inject
        DocumentService(StorageEngine storageEngine, MetricsCollector metrics) {
            this.storageEngine = storageEngine;
            this.metrics = metrics;
        }
    }

    @Component
    static class QualifiedDocumentService {
        final StorageEngine primaryStorage;

        @Inject
        private MetricsCollector fieldMetrics;

        private StorageEngine archiveStorage;

        @Inject
        QualifiedDocumentService(@Qualifier("memory") StorageEngine primaryStorage) {
            this.primaryStorage = primaryStorage;
        }

        @Inject
        void setArchiveStorage(@Qualifier("s3") StorageEngine archiveStorage) {
            this.archiveStorage = archiveStorage;
        }
    }

    // --- Prototype scope fixture ---

    @Component
    @Scope(ScopeType.PROTOTYPE)
    static class PrototypeTask {
        static final AtomicInteger CREATED = new AtomicInteger();
        static final AtomicInteger POST_CONSTRUCTS = new AtomicInteger();
        static final AtomicInteger PRE_DESTROYS = new AtomicInteger();

        @Inject
        private MetricsCollector sharedSingleton;

        PrototypeTask() {
            CREATED.incrementAndGet();
        }

        @PostConstruct
        void init() {
            POST_CONSTRUCTS.incrementAndGet();
        }

        @PreDestroy
        void destroy() {
            PRE_DESTROYS.incrementAndGet();
        }
    }

    // --- Eager initialization fixtures ---

    @Component
    @Eager
    static class EagerStartupHook {
        static final AtomicInteger INITIALIZED_COUNT = new AtomicInteger();

        @PostConstruct
        void onStart() {
            INITIALIZED_COUNT.incrementAndGet();
        }
    }

    @Component
    static class LazyByDefaultComponent {
        static final AtomicInteger INITIALIZED_COUNT = new AtomicInteger();

        @PostConstruct
        void onStart() {
            INITIALIZED_COUNT.incrementAndGet();
        }
    }

    // --- Non-static inner component fixture ---

    @Component
    static class OuterModule {
        String prefix() {
            return "outer:";
        }

        @Component
        class InnerHandler {
            private final MetricsCollector metrics;

            @Inject
            InnerHandler(MetricsCollector metrics) {
                this.metrics = metrics;
            }

            String handle(String value) {
                return prefix() + value;
            }
        }
    }

    // --- Missing dependency fixture ---

    interface UnregisteredDependency {
    }

    @Component
    static class ComponentWithMissingDep {
        @Inject
        ComponentWithMissingDep(UnregisteredDependency missing) {
        }
    }

    // --- Circular dependency fixtures ---

    @Component
    static class DirectA {
        @Inject
        DirectA(DirectB b) {
        }
    }

    @Component
    static class DirectB {
        @Inject
        DirectB(DirectA a) {
        }
    }

    @Component
    static class IndirectA {
        @Inject
        IndirectA(IndirectB b) {
        }
    }

    @Component
    static class IndirectB {
        @Inject
        IndirectB(IndirectC c) {
        }
    }

    @Component
    static class IndirectC {
        @Inject
        IndirectC(IndirectA a) {
        }
    }

    @Component
    static class FieldCycleA {
        @Inject
        FieldCycleB b;
    }

    @Component
    static class FieldCycleB {
        @Inject
        FieldCycleA a;
    }

    // --- Concurrency & lifecycle fixtures ---

    @Component
    static class ThreadSafeSingleton {
        static final AtomicInteger CONSTRUCTOR_CALLS = new AtomicInteger();
        static final AtomicInteger POST_CONSTRUCT_CALLS = new AtomicInteger();

        ThreadSafeSingleton() {
            CONSTRUCTOR_CALLS.incrementAndGet();
        }

        @PostConstruct
        void init() {
            POST_CONSTRUCT_CALLS.incrementAndGet();
        }
    }

    private static final List<String> LIFECYCLE_LOG = Collections.synchronizedList(new ArrayList<>());

    @Component
    static class LifecycleLeaf {
        @PostConstruct
        void init() {
            LIFECYCLE_LOG.add("init:LifecycleLeaf");
        }

        @PreDestroy
        void destroy() {
            LIFECYCLE_LOG.add("destroy:LifecycleLeaf");
        }
    }

    @Component
    static class LifecycleMiddle {
        private final LifecycleLeaf leaf;

        @Inject
        LifecycleMiddle(LifecycleLeaf leaf) {
            this.leaf = leaf;
        }

        @PostConstruct
        void init() {
            assertNotNull(leaf);
            LIFECYCLE_LOG.add("init:LifecycleMiddle");
        }

        @PreDestroy
        void destroy() {
            LIFECYCLE_LOG.add("destroy:LifecycleMiddle");
        }
    }

    @Component
    static class LifecycleTop {
        private final LifecycleMiddle middle;

        @Inject
        LifecycleTop(LifecycleMiddle middle) {
            this.middle = middle;
        }

        @PostConstruct
        void init() {
            assertNotNull(middle);
            LIFECYCLE_LOG.add("init:LifecycleTop");
        }

        @PreDestroy
        void destroy() {
            LIFECYCLE_LOG.add("destroy:LifecycleTop");
        }
    }

    @Test
    void resolvesNestedDependenciesAndReusesSingletons() {
        try (DependencyInjectionContainer container = new DependencyInjectionContainer()) {
            container.register(Level3Repository.class, Level2Service.class, Level1Controller.class);
            container.initialize();

            Level1Controller controller1 = container.getComponent(Level1Controller.class);
            Level1Controller controller2 = container.getComponent(Level1Controller.class);
            Level2Service directService = container.getComponent(Level2Service.class);
            Level3Repository directRepo = container.getComponent(Level3Repository.class);

            assertSame(controller1, controller2);
            assertSame(controller1.service, directService);
            assertSame(controller1.service.repository, directRepo);
        }
    }

    @Test
    void resolvesMultipleDependenciesAndUniqueInterfaceImplementation() {
        try (DependencyInjectionContainer container = new DependencyInjectionContainer()) {
            container.register(InMemoryStorage.class, MetricsCollector.class, DocumentService.class);
            container.initialize();

            DocumentService service = container.getComponent(DocumentService.class);
            assertEquals("in-memory", service.storageEngine.name());
            assertSame(service.storageEngine, container.getComponent(StorageEngine.class));
            assertSame(service.metrics, container.getComponent(MetricsCollector.class));
        }
    }

    @Test
    void resolvesQualifiedDependenciesAcrossConstructorFieldSetterAndLookup() {
        try (DependencyInjectionContainer container = new DependencyInjectionContainer()) {
            container.register(
                    InMemoryStorage.class,
                    S3Storage.class,
                    MetricsCollector.class,
                    QualifiedDocumentService.class
            );
            container.initialize();

            QualifiedDocumentService service = container.getComponent(QualifiedDocumentService.class);
            assertEquals("in-memory", service.primaryStorage.name());
            assertEquals("s3", service.archiveStorage.name());
            assertSame(container.getComponent(MetricsCollector.class), service.fieldMetrics);
            assertSame(service.primaryStorage, container.getComponent(StorageEngine.class, "memory"));
            assertSame(service.archiveStorage, container.getComponent(StorageEngine.class, "s3"));
        }
    }

    @Test
    void createsNewInstancesForPrototypeScopeWhileSharingSingletonDependencies() {
        PrototypeTask.CREATED.set(0);
        PrototypeTask.POST_CONSTRUCTS.set(0);
        PrototypeTask.PRE_DESTROYS.set(0);

        try (DependencyInjectionContainer container = new DependencyInjectionContainer()) {
            container.register(MetricsCollector.class, PrototypeTask.class);
            container.initialize();

            PrototypeTask first = container.getComponent(PrototypeTask.class);
            PrototypeTask second = container.getComponent(PrototypeTask.class);

            assertNotSame(first, second);
            assertSame(first.sharedSingleton, second.sharedSingleton);
            assertEquals(2, PrototypeTask.CREATED.get());
            assertEquals(2, PrototypeTask.POST_CONSTRUCTS.get());
        }

        // Prototype instances are not retained by the container for @PreDestroy shutdown
        assertEquals(0, PrototypeTask.PRE_DESTROYS.get());
    }

    @Test
    void supportsEagerAnnotationAndFullEagerSingletonInitialization() {
        EagerStartupHook.INITIALIZED_COUNT.set(0);
        LazyByDefaultComponent.INITIALIZED_COUNT.set(0);

        try (DependencyInjectionContainer container = new DependencyInjectionContainer()) {
            container.register(EagerStartupHook.class, LazyByDefaultComponent.class);
            container.initialize();

            assertEquals(1, EagerStartupHook.INITIALIZED_COUNT.get());
            assertEquals(0, LazyByDefaultComponent.INITIALIZED_COUNT.get());
        }

        EagerStartupHook.INITIALIZED_COUNT.set(0);
        LazyByDefaultComponent.INITIALIZED_COUNT.set(0);

        try (DependencyInjectionContainer container = new DependencyInjectionContainer()) {
            container.register(EagerStartupHook.class, LazyByDefaultComponent.class);
            container.initialize(true);

            assertEquals(1, EagerStartupHook.INITIALIZED_COUNT.get());
            assertEquals(1, LazyByDefaultComponent.INITIALIZED_COUNT.get());
        }
    }

    @Test
    void instantiatesNonStaticInnerComponentWhenEnclosingClassIsComponent() {
        try (DependencyInjectionContainer container = new DependencyInjectionContainer()) {
            container.register(OuterModule.class, OuterModule.InnerHandler.class, MetricsCollector.class);
            container.initialize();

            OuterModule.InnerHandler handler = container.getComponent(OuterModule.InnerHandler.class);
            assertEquals("outer:ok", handler.handle("ok"));
            assertSame(container.getComponent(MetricsCollector.class), handler.metrics);
        }
    }

    @Test
    void detectsMissingDependency() {
        try (DependencyInjectionContainer container = new DependencyInjectionContainer()) {
            container.register(ComponentWithMissingDep.class);
            container.initialize();

            ComponentNotFoundException ex = assertThrows(
                    ComponentNotFoundException.class,
                    () -> container.getComponent(ComponentWithMissingDep.class)
            );
            assertEquals(UnregisteredDependency.class, ex.getMissingType());
            assertTrue(ex.getMessage().contains("ComponentWithMissingDep"));
        }
    }

    @Test
    void detectsAmbiguousInterfaceImplementations() {
        try (DependencyInjectionContainer container = new DependencyInjectionContainer()) {
            container.register(InMemoryStorage.class, S3Storage.class, MetricsCollector.class, DocumentService.class);
            container.initialize();

            AmbiguousDependencyException ex = assertThrows(
                    AmbiguousDependencyException.class,
                    () -> container.getComponent(DocumentService.class)
            );
            assertEquals(StorageEngine.class, ex.getRequestedType());
            assertEquals(2, ex.getCandidates().size());
        }
    }

    @Test
    void detectsDirectIndirectAndFieldCircularDependenciesWithReadableChain() {
        try (DependencyInjectionContainer container = new DependencyInjectionContainer()) {
            container.register(DirectA.class, DirectB.class);
            container.initialize();

            CircularDependencyException ex = assertThrows(
                    CircularDependencyException.class,
                    () -> container.getComponent(DirectA.class)
            );
            assertEquals(List.of(DirectA.class, DirectB.class, DirectA.class), ex.getDependencyChain());
            assertTrue(ex.getMessage().contains("DirectA -> DirectB -> DirectA"));
        }

        try (DependencyInjectionContainer container = new DependencyInjectionContainer()) {
            container.register(IndirectA.class, IndirectB.class, IndirectC.class);
            container.initialize();

            CircularDependencyException ex = assertThrows(
                    CircularDependencyException.class,
                    () -> container.getComponent(IndirectA.class)
            );
            assertEquals(
                    List.of(IndirectA.class, IndirectB.class, IndirectC.class, IndirectA.class),
                    ex.getDependencyChain()
            );
            assertTrue(ex.getMessage().contains("IndirectA -> IndirectB -> IndirectC -> IndirectA"));
        }

        try (DependencyInjectionContainer container = new DependencyInjectionContainer()) {
            container.register(FieldCycleA.class, FieldCycleB.class);
            container.initialize();

            CircularDependencyException ex = assertThrows(
                    CircularDependencyException.class,
                    () -> container.getComponent(FieldCycleA.class)
            );
            assertEquals(List.of(FieldCycleA.class, FieldCycleB.class, FieldCycleA.class), ex.getDependencyChain());
        }
    }

    @Test
    void createsSingletonSafelyUnderConcurrentRequests() throws Exception {
        ThreadSafeSingleton.CONSTRUCTOR_CALLS.set(0);
        ThreadSafeSingleton.POST_CONSTRUCT_CALLS.set(0);

        int threads = 16;
        try (DependencyInjectionContainer container = new DependencyInjectionContainer()) {
            container.register(ThreadSafeSingleton.class);
            container.initialize();

            ExecutorService pool = Executors.newFixedThreadPool(threads);
            CountDownLatch ready = new CountDownLatch(threads);
            CountDownLatch start = new CountDownLatch(1);
            Set<ThreadSafeSingleton> instances = ConcurrentHashMap.newKeySet();

            List<Callable<ThreadSafeSingleton>> tasks = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                tasks.add(() -> {
                    ready.countDown();
                    start.await();
                    ThreadSafeSingleton instance = container.getComponent(ThreadSafeSingleton.class);
                    instances.add(instance);
                    return instance;
                });
            }

            List<Future<ThreadSafeSingleton>> futures = new ArrayList<>();
            for (Callable<ThreadSafeSingleton> task : tasks) {
                futures.add(pool.submit(task));
            }
            ready.await();
            start.countDown();

            for (Future<ThreadSafeSingleton> future : futures) {
                assertNotNull(future.get());
            }
            pool.shutdown();

            assertEquals(1, instances.size());
            assertEquals(1, ThreadSafeSingleton.CONSTRUCTOR_CALLS.get());
            assertEquals(1, ThreadSafeSingleton.POST_CONSTRUCT_CALLS.get());
        }
    }

    @Test
    void executesLifecycleMethodsInDependencyAndReverseOrderAndRejectsPostShutdownCalls() {
        LIFECYCLE_LOG.clear();

        DependencyInjectionContainer container = new DependencyInjectionContainer();
        container.register(LifecycleLeaf.class, LifecycleMiddle.class, LifecycleTop.class);
        container.initialize();

        LifecycleTop top = container.getComponent(LifecycleTop.class);
        assertNotNull(top);
        assertEquals(
                List.of("init:LifecycleLeaf", "init:LifecycleMiddle", "init:LifecycleTop"),
                LIFECYCLE_LOG
        );

        container.close();

        assertEquals(
                List.of(
                        "init:LifecycleLeaf",
                        "init:LifecycleMiddle",
                        "init:LifecycleTop",
                        "destroy:LifecycleTop",
                        "destroy:LifecycleMiddle",
                        "destroy:LifecycleLeaf"
                ),
                LIFECYCLE_LOG
        );

        assertTrue(container.isClosed());
        assertThrows(DependencyInjectionException.class, () -> container.getComponent(LifecycleTop.class));
        assertThrows(DependencyInjectionException.class, () -> container.scan("com.minidi.scanner.fixtures"));
    }

    @Test
    void scansPackageAndInitializesContainerEndToEnd() {
        try (DependencyInjectionContainer container = new DependencyInjectionContainer()) {
            container.scan("com.minidi.scanner.fixtures");
            container.initialize();

            assertTrue(container.isInitialized());
            assertNotNull(container.getComponent(com.minidi.scanner.fixtures.RootComponent.class));
            assertNotNull(container.getComponent(com.minidi.scanner.fixtures.nested.NestedComponent.class));
        }
    }
}
