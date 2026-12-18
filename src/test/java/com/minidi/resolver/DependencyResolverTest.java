package com.minidi.resolver;

import com.minidi.annotation.Component;
import com.minidi.annotation.Inject;
import com.minidi.exception.AmbiguousDependencyException;
import com.minidi.exception.ComponentNotFoundException;
import com.minidi.registry.ComponentRegistry;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Constructor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DependencyResolverTest {

    interface MessageSender {
    }

    @Component
    static class EmailSender implements MessageSender {
    }

    @Component
    static class SmsSender implements MessageSender {
    }

    @Component
    static class AuditLog {
    }

    @Component
    static class NotificationCoordinator {
        @Inject
        NotificationCoordinator(MessageSender sender, AuditLog auditLog) {
        }
    }

    @Test
    void resolvesMultipleConstructorDependenciesIncludingInterface() throws NoSuchMethodException {
        ComponentRegistry registry = new ComponentRegistry();
        registry.register(EmailSender.class);
        registry.register(AuditLog.class);
        registry.register(NotificationCoordinator.class);

        EmailSender emailSender = new EmailSender();
        AuditLog auditLog = new AuditLog();

        DependencyResolver resolver = new DependencyResolver(registry);
        Constructor<?> ctor = NotificationCoordinator.class.getDeclaredConstructor(MessageSender.class, AuditLog.class);
        Object[] args = resolver.resolveConstructorDependencies(
                NotificationCoordinator.class,
                ctor,
                type -> type == EmailSender.class ? emailSender : auditLog
        );

        assertEquals(2, args.length);
        assertSame(emailSender, args[0]);
        assertSame(auditLog, args[1]);
    }

    @Test
    void includesDependentComponentContextWhenDependencyIsMissing() throws NoSuchMethodException {
        ComponentRegistry registry = new ComponentRegistry();
        registry.register(NotificationCoordinator.class);

        DependencyResolver resolver = new DependencyResolver(registry);
        Constructor<?> ctor = NotificationCoordinator.class.getDeclaredConstructor(MessageSender.class, AuditLog.class);

        ComponentNotFoundException ex = assertThrows(ComponentNotFoundException.class, () ->
                resolver.resolveConstructorDependencies(NotificationCoordinator.class, ctor, type -> null));
        assertEquals(MessageSender.class, ex.getMissingType());
        assertTrue(ex.getMessage().contains("NotificationCoordinator"));
    }

    @Test
    void includesDependentComponentContextWhenDependencyIsAmbiguous() throws NoSuchMethodException {
        ComponentRegistry registry = new ComponentRegistry();
        registry.register(EmailSender.class);
        registry.register(SmsSender.class);
        registry.register(AuditLog.class);
        registry.register(NotificationCoordinator.class);

        DependencyResolver resolver = new DependencyResolver(registry);
        Constructor<?> ctor = NotificationCoordinator.class.getDeclaredConstructor(MessageSender.class, AuditLog.class);

        AmbiguousDependencyException ex = assertThrows(AmbiguousDependencyException.class, () ->
                resolver.resolveConstructorDependencies(NotificationCoordinator.class, ctor, type -> null));
        assertEquals(MessageSender.class, ex.getRequestedType());
        assertTrue(ex.getMessage().contains("NotificationCoordinator"));
    }
}
