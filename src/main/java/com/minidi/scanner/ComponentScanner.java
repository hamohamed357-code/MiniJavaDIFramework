package com.minidi.scanner;

import com.minidi.annotation.Component;
import com.minidi.exception.DependencyInjectionException;
import com.minidi.exception.InvalidComponentException;
import io.github.classgraph.ClassGraph;
import io.github.classgraph.ClassInfo;
import io.github.classgraph.ScanResult;

import java.lang.reflect.Modifier;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Discovers concrete classes annotated with {@link Component} in specified packages using ClassGraph.
 */
public class ComponentScanner {

    private static final Logger LOGGER = Logger.getLogger(ComponentScanner.class.getName());

    /**
     * Scans the given base package and all of its subpackages for {@link Component}-annotated classes.
     *
     * @param basePackage the root package to scan
     * @return an ordered, deduplicated set of discovered component classes
     */
    public Set<Class<?>> scan(String basePackage) {
        if (basePackage == null || basePackage.isBlank()) {
            throw new InvalidComponentException("Base package name must not be null or blank.");
        }
        return scan(new String[]{basePackage});
    }

    /**
     * Scans one or more base packages and their subpackages for {@link Component}-annotated classes.
     *
     * @param basePackages the root packages to scan
     * @return an ordered, deduplicated set of discovered component classes
     */
    public Set<Class<?>> scan(String... basePackages) {
        if (basePackages == null || basePackages.length == 0) {
            throw new InvalidComponentException("At least one base package must be provided for scanning.");
        }
        for (String pkg : basePackages) {
            if (pkg == null || pkg.isBlank()) {
                throw new InvalidComponentException("Base package name must not be null or blank.");
            }
        }

        Set<Class<?>> discovered = new LinkedHashSet<>();
        try (ScanResult scanResult = new ClassGraph()
                .enableClassInfo()
                .enableAnnotationInfo()
                .acceptPackages(basePackages)
                .scan()) {

            List<ClassInfo> annotated = scanResult.getClassesWithAnnotation(Component.class.getName());
            annotated.stream()
                    .filter(this::isInstantiableCandidate)
                    .sorted(Comparator.comparing(ClassInfo::getName))
                    .forEach(classInfo -> {
                        Class<?> clazz = loadClassSafely(classInfo);
                        if (isValidConcreteClass(clazz)) {
                            discovered.add(clazz);
                        } else {
                            LOGGER.log(Level.FINE, "Skipping non-instantiable @Component type: {0}", clazz.getName());
                        }
                    });
        } catch (DependencyInjectionException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new DependencyInjectionException(
                    "Failed to scan packages " + String.join(", ", basePackages) + ": " + ex.getMessage(), ex);
        }

        LOGGER.log(Level.FINE, "Discovered {0} @Component class(es) in packages {1}",
                new Object[]{discovered.size(), String.join(", ", basePackages)});
        return discovered;
    }

    private boolean isInstantiableCandidate(ClassInfo classInfo) {
        return !classInfo.isInterface()
                && !classInfo.isAbstract()
                && !classInfo.isAnnotation()
                && !classInfo.isEnum();
    }

    private Class<?> loadClassSafely(ClassInfo classInfo) {
        try {
            return classInfo.loadClass();
        } catch (Throwable ex) {
            throw new DependencyInjectionException(
                    "Failed to load discovered component class " + classInfo.getName(), ex);
        }
    }

    private boolean isValidConcreteClass(Class<?> clazz) {
        if (clazz.isInterface()
                || Modifier.isAbstract(clazz.getModifiers())
                || clazz.isAnnotation()
                || clazz.isEnum()
                || clazz.isLocalClass()
                || clazz.isAnonymousClass()) {
            return false;
        }
        if (clazz.isMemberClass() && !Modifier.isStatic(clazz.getModifiers())) {
            Class<?> enclosing = clazz.getEnclosingClass();
            return enclosing != null && enclosing.isAnnotationPresent(Component.class);
        }
        return true;
    }
}
