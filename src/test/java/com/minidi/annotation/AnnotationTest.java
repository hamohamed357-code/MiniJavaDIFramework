package com.minidi.annotation;

import org.junit.jupiter.api.Test;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.Arrays;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class AnnotationTest {

    @Test
    void annotationsShouldHaveRuntimeRetention() {
        assertRuntimeRetention(Component.class);
        assertRuntimeRetention(Inject.class);
        assertRuntimeRetention(PostConstruct.class);
        assertRuntimeRetention(PreDestroy.class);
        assertRuntimeRetention(Scope.class);
        assertRuntimeRetention(Qualifier.class);
        assertRuntimeRetention(Eager.class);
    }

    @Test
    void annotationsShouldTargetExpectedElements() {
        assertTargets(Component.class, Set.of(ElementType.TYPE));
        assertTargets(Inject.class, Set.of(ElementType.CONSTRUCTOR, ElementType.FIELD, ElementType.METHOD));
        assertTargets(PostConstruct.class, Set.of(ElementType.METHOD));
        assertTargets(PreDestroy.class, Set.of(ElementType.METHOD));
        assertTargets(Scope.class, Set.of(ElementType.TYPE));
        assertTargets(Qualifier.class, Set.of(
                ElementType.TYPE, ElementType.PARAMETER, ElementType.FIELD, ElementType.METHOD));
        assertTargets(Eager.class, Set.of(ElementType.TYPE));
    }

    private void assertRuntimeRetention(Class<?> annotationClass) {
        Retention retention = annotationClass.getAnnotation(Retention.class);
        assertNotNull(retention, annotationClass.getSimpleName() + " must declare @Retention");
        assertEquals(RetentionPolicy.RUNTIME, retention.value());
    }

    private void assertTargets(Class<?> annotationClass, Set<ElementType> expected) {
        Target target = annotationClass.getAnnotation(Target.class);
        assertNotNull(target, annotationClass.getSimpleName() + " must declare @Target");
        assertEquals(expected, Set.copyOf(Arrays.asList(target.value())));
    }
}
