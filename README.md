# Mini Java Dependency Injection Framework

A lightweight Dependency Injection (DI) and Inversion of Control (IoC) container for Java 17 built from scratch using the Java Reflection API, ClassGraph for classpath component scanning, and JUnit 5 for testing.

## Overview

`MiniJavaDIFramework` implements the core mechanics of a modern IoC container without external DI frameworks:

- **Framework Core (`com.minidi.*`):** Application-agnostic DI engine supporting package scanning, constructor/field/method injection, singleton and prototype scopes, `@Qualifier` disambiguation, `@Eager` initialization, circular dependency detection, and `@PostConstruct` / `@PreDestroy` lifecycle management.
- **Demo Application (`com.minidi.demo.*`):** A standalone user-management example (`Application`, `UserController`, `UserService`, `NotificationService`, `DatabaseRepository`) wired entirely by the container.

## Key Features

- **Annotation-Driven Component Model:** Supports `@Component`, `@Inject`, `@Qualifier`, `@Scope` (`SINGLETON` / `PROTOTYPE`), `@Eager`, `@PostConstruct`, and `@PreDestroy`.
- **Recursive Package Scanning:** Discovers concrete `@Component` classes (including static/non-static nested components where applicable) via ClassGraph while ignoring interfaces, abstract classes, enums, and annotations.
- **Constructor, Field, and Method Injection:** Automatically resolves single-constructor components or `@Inject`-annotated constructors, then populates `@Inject` fields and setter/injection methods across the class hierarchy.
- **Qualifier Disambiguation:** Resolves multiple implementations of an interface or base type via `@Qualifier` on types, constructor parameters, fields, and setter methods, or programmatically via `container.getComponent(Type.class, "qualifier")`.
- **Thread-Safe Scopes & Initialization Modes:** Caches `SINGLETON` beans in a `ConcurrentHashMap` protected by `ReentrantLock` double-checked locking; creates fresh instances on each request for `PROTOTYPE` beans; supports lazy and `@Eager` initialization.
- **Circular Dependency Detection:** Tracks active resolution paths on an in-flight stack and throws `CircularDependencyException` with the exact cycle chain (e.g., `DirectA -> DirectB -> DirectA`).
- **Deterministic Lifecycle Management:** Validates and runs `@PostConstruct` after injection, and invokes `@PreDestroy` once per managed singleton in **reverse initialization order** when `container.close()` runs (implementing `AutoCloseable`).

## Technology Stack

- **Language:** Java 17 (`java.lang.reflect`, `java.util.concurrent`, `java.util.logging`, `AutoCloseable`)
- **Classpath Scanning:** ClassGraph (`io.github.classgraph:classgraph` 4.8.179)
- **Build & Execution:** Apache Maven (`maven-compiler-plugin`, `maven-surefire-plugin`, `maven-jar-plugin`, `exec-maven-plugin`)
- **Testing:** JUnit 5 (`org.junit.jupiter:junit-jupiter` 5.11.0)

## Architecture

```text
src/main/java/com/minidi/
├── annotation/          # @Component, @Inject, @Qualifier, @Scope, ScopeType, @Eager, @PostConstruct, @PreDestroy
├── scanner/             # ComponentScanner (ClassGraph-based package discovery)
├── registry/            # ComponentRegistry (type registration, scopes, qualifier lookup)
├── resolver/            # DependencyResolver (constructor, field, and method dependency resolution)
├── factory/             # ObjectFactory (constructor selection, reflective instantiation, member injection)
├── lifecycle/           # LifecycleManager (@PostConstruct & reverse-order @PreDestroy)
├── container/           # DependencyInjectionContainer (IoC coordinator & AutoCloseable lifecycle)
├── exception/           # AmbiguousDependencyException, CircularDependencyException, ComponentInstantiationException,
│                        # ComponentNotFoundException, DependencyInjectionException, InvalidComponentException
└── demo/                # Standalone demo application (controller, service, repository, notification)
```

### Component Resolution Flow

1. **Scan (`ComponentScanner`):** Scans base package(s) and passes discovered `@Component` classes to `ComponentRegistry`.
2. **Register (`ComponentRegistry`):** Indexes concrete classes, implemented interfaces/supertypes, `@Scope`, `@Eager`, and `@Qualifier` metadata, rejecting invalid or duplicate registrations.
3. **Resolve & Instantiate (`DependencyResolver` + `ObjectFactory`):**
   - Selects either the single constructor or the unique `@Inject` constructor (throwing `InvalidComponentException` on ambiguity).
   - Recursively resolves constructor arguments while checking the active resolution stack for cycles.
   - Injects non-static, non-final `@Inject` fields and invokes `@Inject` methods across superclasses.
4. **Lifecycle (`LifecycleManager`):** Validates signature rules and executes `@PostConstruct`; tracks initialized singletons to invoke `@PreDestroy` in reverse order on `container.close()`.

## Usage Example

```java
try (DependencyInjectionContainer container = new DependencyInjectionContainer()) {
    container.scan("com.minidi.demo");
    container.initialize(); // Or initialize(true) to pre-instantiate all singletons

    UserController controller = container.getComponent(UserController.class);
    controller.processUserWelcome("u-101");
} // Automatically invokes @PreDestroy in reverse initialization order
```

## Prerequisites

- **Java Development Kit (JDK) 17+** (`JAVA_HOME` configured)
- **Apache Maven 3.8+**

## Installation, Execution, and Testing

### Run the Automated Test Suite

```bash
mvn clean test
```

Runs all 36 JUnit 5 unit and integration tests across `annotation`, `scanner`, `registry`, `resolver`, `factory`, `lifecycle`, and `container`.

### Run the Demo Application

```bash
mvn -q exec:java
```

### Package the JAR

```bash
mvn clean package
```

On Windows, you can also use the interactive launcher script:

```bat
run.bat          # Interactive menu
run.bat demo     # Run the demo application
run.bat test     # Run all JUnit 5 tests
run.bat package  # Build and package JAR
```

*(Note: This is a framework library with a CLI demonstration application, so it does not provide a GUI window.)*
