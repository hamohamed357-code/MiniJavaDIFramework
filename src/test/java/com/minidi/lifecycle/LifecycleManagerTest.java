package com.minidi.lifecycle;

import com.minidi.annotation.PostConstruct;
import com.minidi.annotation.PreDestroy;
import com.minidi.exception.InvalidComponentException;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class LifecycleManagerTest {

    static class TrackedComponent {
        final String name;
        final List<String> events;
        final AtomicInteger initCount = new AtomicInteger();

        TrackedComponent(String name, List<String> events) {
            this.name = name;
            this.events = events;
        }

        @PostConstruct
        void onInit() {
            initCount.incrementAndGet();
            events.add("init:" + name);
        }

        @PreDestroy
        void onDestroy() {
            events.add("destroy:" + name);
        }
    }

    static class FailingPreDestroyComponent {
        private final List<String> events;

        FailingPreDestroyComponent(List<String> events) {
            this.events = events;
        }

        @PreDestroy
        void failOnDestroy() {
            events.add("destroy:failing");
            throw new IllegalStateException("shutdown error");
        }
    }

    static class ParameterizedPostConstruct {
        @PostConstruct
        void init(String unexpected) {
        }
    }

    static class StaticPreDestroy {
        @PreDestroy
        static void destroy() {
        }
    }

    @Test
    void executesPostConstructOnceAndPreDestroyInReverseOrder() {
        LifecycleManager manager = new LifecycleManager();
        List<String> events = new ArrayList<>();

        TrackedComponent first = new TrackedComponent("first", events);
        TrackedComponent second = new TrackedComponent("second", events);

        manager.initializeComponent(first);
        manager.initializeComponent(first); // idempotent on same instance
        manager.initializeComponent(second);

        assertEquals(1, first.initCount.get());
        assertEquals(List.of("init:first", "init:second"), events);

        manager.shutdown();
        assertEquals(List.of("init:first", "init:second", "destroy:second", "destroy:first"), events);
    }

    @Test
    void continuesShuttingDownRemainingComponentsWhenOnePreDestroyFails() {
        LifecycleManager manager = new LifecycleManager();
        List<String> events = new ArrayList<>();

        TrackedComponent base = new TrackedComponent("base", events);
        FailingPreDestroyComponent failing = new FailingPreDestroyComponent(events);
        TrackedComponent top = new TrackedComponent("top", events);

        manager.initializeComponent(base);
        manager.initializeComponent(failing);
        manager.initializeComponent(top);

        manager.shutdown();

        assertEquals(
                List.of("init:base", "init:top", "destroy:top", "destroy:failing", "destroy:base"),
                events
        );
    }

    @Test
    void rejectsLifecycleMethodsWithParametersOrStaticModifier() {
        LifecycleManager manager = new LifecycleManager();

        assertThrows(InvalidComponentException.class,
                () -> manager.initializeComponent(new ParameterizedPostConstruct()));
        assertThrows(InvalidComponentException.class,
                () -> manager.initializeComponent(new StaticPreDestroy()));
    }
}
