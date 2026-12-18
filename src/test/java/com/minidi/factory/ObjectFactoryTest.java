package com.minidi.factory;

import com.minidi.annotation.Component;
import com.minidi.annotation.Inject;
import com.minidi.annotation.Qualifier;
import com.minidi.exception.ComponentInstantiationException;
import com.minidi.exception.InvalidComponentException;
import com.minidi.registry.ComponentRegistry;
import com.minidi.resolver.DependencyResolver;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ObjectFactoryTest {

    @Component
    static class LeafDependency {
    }

    interface Channel {
        String id();
    }

    @Component("primary")
    static class PrimaryChannel implements Channel {
        @Override
        public String id() {
            return "primary";
        }
    }

    @Component("backup")
    static class BackupChannel implements Channel {
        @Override
        public String id() {
            return "backup";
        }
    }

    @Component
    static class SingleConstructorNoInject {
        final LeafDependency dep;

        SingleConstructorNoInject(LeafDependency dep) {
            this.dep = dep;
        }
    }

    @Component
    static class MultipleConstructorsWithOneInject {
        final String mode;

        MultipleConstructorsWithOneInject() {
            this.mode = "default";
        }

        @Inject
        MultipleConstructorsWithOneInject(LeafDependency dep) {
            this.mode = "injected";
        }
    }

    @Component
    static class MultipleInjectConstructors {
        @Inject
        MultipleInjectConstructors() {
        }

        @Inject
        MultipleInjectConstructors(LeafDependency dep) {
        }
    }

    @Component
    static class MultipleConstructorsNoInject {
        MultipleConstructorsNoInject() {
        }

        MultipleConstructorsNoInject(LeafDependency dep) {
        }
    }

    @Component
    static class FailingConstructor {
        FailingConstructor() {
            throw new IllegalStateException("boom");
        }
    }

    static class BaseWithFieldInjection {
        @Inject
        @Qualifier("primary")
        protected Channel baseChannel;
    }

    @Component
    static class FieldAndSetterInjected extends BaseWithFieldInjection {
        @Inject
        private LeafDependency fieldDep;

        private Channel setterChannel;

        @Inject
        void configureChannel(@Qualifier("backup") Channel channel) {
            this.setterChannel = channel;
        }
    }

    @Component
    static class InvalidStaticFieldComponent {
        @Inject
        static LeafDependency badField;
    }

    @Component
    static class InvalidFinalFieldComponent {
        @Inject
        final LeafDependency badFinalField = null;
    }

    @Component
    static class InvalidStaticMethodComponent {
        @Inject
        static void badMethod(LeafDependency dep) {
        }
    }

    @Test
    void usesSingleConstructorAutomaticallyWithoutInjectAnnotation() {
        ComponentRegistry registry = new ComponentRegistry();
        registry.register(LeafDependency.class);
        registry.register(SingleConstructorNoInject.class);
        DependencyResolver resolver = new DependencyResolver(registry);
        ObjectFactory factory = new ObjectFactory();

        SingleConstructorNoInject instance = factory.createInstance(
                SingleConstructorNoInject.class,
                resolver,
                type -> new LeafDependency()
        );
        assertNotNull(instance);
        assertNotNull(instance.dep);
    }

    @Test
    void selectsAnnotatedConstructorWhenMultipleConstructorsExist() {
        ComponentRegistry registry = new ComponentRegistry();
        registry.register(LeafDependency.class);
        registry.register(MultipleConstructorsWithOneInject.class);
        DependencyResolver resolver = new DependencyResolver(registry);
        ObjectFactory factory = new ObjectFactory();

        MultipleConstructorsWithOneInject instance = factory.createInstance(
                MultipleConstructorsWithOneInject.class,
                resolver,
                type -> new LeafDependency()
        );
        assertEquals("injected", instance.mode);
    }

    @Test
    void injectsFieldsIncludingSuperclassAndSetterMethodsWithQualifiers() {
        ComponentRegistry registry = new ComponentRegistry();
        registry.register(LeafDependency.class);
        registry.register(PrimaryChannel.class);
        registry.register(BackupChannel.class);
        registry.register(FieldAndSetterInjected.class);

        LeafDependency leaf = new LeafDependency();
        PrimaryChannel primary = new PrimaryChannel();
        BackupChannel backup = new BackupChannel();

        DependencyResolver resolver = new DependencyResolver(registry);
        ObjectFactory factory = new ObjectFactory();

        FieldAndSetterInjected instance = factory.createInstance(
                FieldAndSetterInjected.class,
                resolver,
                type -> null
        );
        factory.injectMembers(instance, resolver, type -> {
            if (type == LeafDependency.class) {
                return leaf;
            }
            if (type == PrimaryChannel.class) {
                return primary;
            }
            if (type == BackupChannel.class) {
                return backup;
            }
            return null;
        });

        assertSame(leaf, instance.fieldDep);
        assertSame(primary, instance.baseChannel);
        assertSame(backup, instance.setterChannel);
    }

    @Test
    void rejectsInvalidFieldAndMethodInjectAnnotations() {
        ComponentRegistry registry = new ComponentRegistry();
        registry.register(LeafDependency.class);
        DependencyResolver resolver = new DependencyResolver(registry);
        ObjectFactory factory = new ObjectFactory();

        assertThrows(InvalidComponentException.class, () ->
                factory.injectMembers(new InvalidStaticFieldComponent(), resolver, type -> new LeafDependency()));
        assertThrows(InvalidComponentException.class, () ->
                factory.injectMembers(new InvalidFinalFieldComponent(), resolver, type -> new LeafDependency()));
        assertThrows(InvalidComponentException.class, () ->
                factory.injectMembers(new InvalidStaticMethodComponent(), resolver, type -> new LeafDependency()));
    }

    @Test
    void throwsWhenMultipleConstructorsHaveInject() {
        ObjectFactory factory = new ObjectFactory();
        assertThrows(InvalidComponentException.class, () -> factory.selectConstructor(MultipleInjectConstructors.class));
    }

    @Test
    void throwsWhenMultipleConstructorsHaveNoInject() {
        ObjectFactory factory = new ObjectFactory();
        assertThrows(InvalidComponentException.class, () -> factory.selectConstructor(MultipleConstructorsNoInject.class));
    }

    @Test
    void wrapsConstructorExceptionsInComponentInstantiationException() {
        ComponentRegistry registry = new ComponentRegistry();
        registry.register(FailingConstructor.class);
        DependencyResolver resolver = new DependencyResolver(registry);
        ObjectFactory factory = new ObjectFactory();

        assertThrows(ComponentInstantiationException.class, () ->
                factory.createInstance(FailingConstructor.class, resolver, type -> null));
    }
}
