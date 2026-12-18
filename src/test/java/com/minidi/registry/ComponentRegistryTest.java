package com.minidi.registry;

import com.minidi.annotation.Component;
import com.minidi.annotation.Qualifier;
import com.minidi.exception.AmbiguousDependencyException;
import com.minidi.exception.ComponentNotFoundException;
import com.minidi.exception.InvalidComponentException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ComponentRegistryTest {

    interface PaymentGateway {
    }

    @Component("stripe")
    static class StripeGateway implements PaymentGateway {
    }

    @Component
    @Qualifier("paypal")
    static class PaypalGateway implements PaymentGateway {
    }

    @Component("stripe")
    static class DuplicateStripeGateway implements PaymentGateway {
    }

    @Component("one")
    @Qualifier("two")
    static class ConflictingNameComponent {
    }

    static class UnannotatedType {
    }

    @Component
    static abstract class AbstractComponent {
    }

    @Component
    static class EnclosingComponent {
        @Component
        class InnerComponent {
        }
    }

    static class NonComponentEnclosing {
        @Component
        class OrphanInnerComponent {
        }
    }

    @Test
    void preventsDuplicateRegistration() {
        ComponentRegistry registry = new ComponentRegistry();
        assertTrue(registry.register(StripeGateway.class));
        assertFalse(registry.register(StripeGateway.class));
        assertEquals(1, registry.size());
    }

    @Test
    void resolvesInterfaceWhenSingleImplementationRegistered() {
        ComponentRegistry registry = new ComponentRegistry();
        registry.register(StripeGateway.class);

        Class<?> resolved = registry.resolveImplementation(PaymentGateway.class);
        assertEquals(StripeGateway.class, resolved);
    }

    @Test
    void resolvesQualifiedImplementationWhenMultipleImplementationsExist() {
        ComponentRegistry registry = new ComponentRegistry();
        registry.register(StripeGateway.class);
        registry.register(PaypalGateway.class);

        assertEquals(StripeGateway.class, registry.resolveImplementation(PaymentGateway.class, "stripe"));
        assertEquals(PaypalGateway.class, registry.resolveImplementation(PaymentGateway.class, "paypal"));
        assertThrows(ComponentNotFoundException.class,
                () -> registry.resolveImplementation(PaymentGateway.class, "adyen"));
    }

    @Test
    void throwsAmbiguousDependencyExceptionWhenMultipleImplementationsMatch() {
        ComponentRegistry registry = new ComponentRegistry();
        registry.register(StripeGateway.class);
        registry.register(PaypalGateway.class);

        AmbiguousDependencyException ex = assertThrows(
                AmbiguousDependencyException.class,
                () -> registry.resolveImplementation(PaymentGateway.class)
        );
        assertEquals(PaymentGateway.class, ex.getRequestedType());
        assertEquals(2, ex.getCandidates().size());

        registry.register(DuplicateStripeGateway.class);
        assertThrows(AmbiguousDependencyException.class,
                () -> registry.resolveImplementation(PaymentGateway.class, "stripe"));
    }

    @Test
    void throwsComponentNotFoundWhenMissing() {
        ComponentRegistry registry = new ComponentRegistry();
        assertThrows(ComponentNotFoundException.class, () -> registry.resolveImplementation(PaymentGateway.class));
    }

    @Test
    void rejectsInvalidComponentsAndAcceptsValidInnerComponent() {
        ComponentRegistry registry = new ComponentRegistry();
        assertThrows(InvalidComponentException.class, () -> registry.register(UnannotatedType.class));
        assertThrows(InvalidComponentException.class, () -> registry.register(PaymentGateway.class));
        assertThrows(InvalidComponentException.class, () -> registry.register(AbstractComponent.class));
        assertThrows(InvalidComponentException.class, () -> registry.register(ConflictingNameComponent.class));
        assertThrows(InvalidComponentException.class,
                () -> registry.register(NonComponentEnclosing.OrphanInnerComponent.class));

        assertTrue(registry.register(EnclosingComponent.class));
        assertTrue(registry.register(EnclosingComponent.InnerComponent.class));
    }
}
