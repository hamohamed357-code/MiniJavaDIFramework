package com.minidi.scanner;

import com.minidi.exception.InvalidComponentException;
import com.minidi.scanner.fixtures.AnnotatedAbstractClass;
import com.minidi.scanner.fixtures.AnnotatedInterface;
import com.minidi.scanner.fixtures.PlainPojo;
import com.minidi.scanner.fixtures.RootComponent;
import com.minidi.scanner.fixtures.nested.NestedComponent;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ComponentScannerTest {

    @Test
    void scansPackageAndNestedSubpackagesAndIgnoresNonInstantiableTypes() {
        ComponentScanner scanner = new ComponentScanner();

        Set<Class<?>> discovered = scanner.scan("com.minidi.scanner.fixtures");

        assertEquals(2, discovered.size());
        assertTrue(discovered.contains(RootComponent.class));
        assertTrue(discovered.contains(NestedComponent.class));
        assertFalse(discovered.contains(PlainPojo.class));
        assertFalse(discovered.contains(AnnotatedInterface.class));
        assertFalse(discovered.contains(AnnotatedAbstractClass.class));
    }

    @Test
    void avoidsDuplicateEntriesWhenScanningOverlappingPackages() {
        ComponentScanner scanner = new ComponentScanner();

        Set<Class<?>> discovered = scanner.scan(
                "com.minidi.scanner.fixtures",
                "com.minidi.scanner.fixtures.nested"
        );

        assertEquals(2, discovered.size());
        assertTrue(discovered.contains(RootComponent.class));
        assertTrue(discovered.contains(NestedComponent.class));
    }

    @Test
    void throwsOnBlankPackageName() {
        ComponentScanner scanner = new ComponentScanner();
        assertThrows(InvalidComponentException.class, () -> scanner.scan("   "));
        assertThrows(InvalidComponentException.class, () -> scanner.scan((String) null));
    }
}
