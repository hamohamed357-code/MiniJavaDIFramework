# Mini Java Dependency Injection Framework

A lightweight, custom Dependency Injection (DI) and Inversion of Control (IoC) framework for Java 17 built from scratch using the Java Reflection API, ClassGraph for classpath component scanning, and JUnit 5 for testing.

---

## 1. Project Overview

Mini Java DI Framework automatically discovers managed classes, inspects constructor, field, and setter/method dependencies via reflection, builds object graphs recursively, supports singleton and prototype scopes, disambiguates multiple implementations with `@Qualifier`, supports eager or lazy initialization, detects circular dependencies, and manages `@PostConstruct` and `@PreDestroy` lifecycle hooks.

### Framework vs. Demo Application

- **Framework (`com.minidi.annotation`, `com.minidi.container`, `com.minidi.scanner`, `com.minidi.registry`, `com.minidi.resolver`, `com.minidi.factory`, `com.minidi.lifecycle`, `com.minidi.exception`)**: Reusable, application-agnostic DI engine with zero references to demo classes.
- **Demo Application (`com.minidi.demo.*`)**: A standalone user-management sample (`UserController`, `UserService`, `NotificationService`, `DatabaseRepository`, and `Application`) that uses the framework without manually instantiating any managed component.

---

## 2. Core Concepts

### What is Dependency Injection (DI)?
Dependency Injection is a design pattern where a class receives the objects it depends on (its dependencies) from an external coordinator rather than constructing them itself (`new ...`). This decouples components, improves testability, and makes object graphs easier to maintain.

### What is an IoC Container?
An Inversion of Control (IoC) container is the runtime engine responsible for discovering components, resolving their dependency graphs, instantiating objects in the right order, managing their scopes, and invoking lifecycle callbacks during startup and shutdown.

---

## 3. Technologies Used

- **Java 17** (Reflection API, `java.util.logging`, `AutoCloseable`, `ReentrantLock`, `ConcurrentHashMap`)
- **Maven** (build and dependency management)
- **ClassGraph** (`io.github.classgraph:classgraph`) — used strictly for package/subpackage class discovery
- **JUnit 5** (`org.junit.jupiter:junit-jupiter`) — unit and integration testing

---

## 4. Framework Architecture

```
src/main/java/com/minidi/
├── annotation/          # @Component, @Inject, @Qualifier, @Scope, ScopeType, @Eager, @PostConstruct, @PreDestroy
├── scanner/             # ComponentScanner (ClassGraph-based package discovery)
├── registry/            # ComponentRegistry (type registration, scopes, qualifier lookup)
├── resolver/            # DependencyResolver (constructor, field, and method dependency resolution)
├── factory/             # ObjectFactory (constructor selection, reflective instantiation, member injection)
├── lifecycle/           # LifecycleManager (@PostConstruct & reverse-order @PreDestroy)
├── container/           # DependencyInjectionContainer (IoC coordinator & scope management)
├── exception/           # Dedicated DI exception hierarchy
└── demo/                # Sample user-management application
```

---

## 5. Custom Annotations

| Annotation | Target | Retention | Purpose |
| :--- | :--- | :--- | :--- |
| `@Component` | `TYPE` | `RUNTIME` | Marks a concrete class as a managed component (singleton by default; optional `value` acts as a component name/qualifier). |
| `@Inject` | `CONSTRUCTOR`, `FIELD`, `METHOD` | `RUNTIME` | Marks the injection constructor (optional if only one constructor exists), or non-static fields / setter methods to inject after construction. |
| `@Qualifier` | `TYPE`, `PARAMETER`, `FIELD`, `METHOD` | `RUNTIME` | Names an implementation or disambiguates a dependency injection point when multiple implementations match a type. |
| `@Scope` | `TYPE` | `RUNTIME` | Sets the component scope (`ScopeType.SINGLETON` or `ScopeType.PROTOTYPE`). |
| `@Eager` | `TYPE` | `RUNTIME` | Marks a singleton component to be pre-instantiated automatically during `container.initialize()`. |
| `@PostConstruct` | `METHOD` | `RUNTIME` | Marks a parameterless, non-static method to run once per instance after dependency injection completes. |
| `@PreDestroy` | `METHOD` | `RUNTIME` | Marks a parameterless, non-static method to run once per singleton when the container closes. |

---

## 6. How Framework Mechanics Work

### Component Scanning
`ComponentScanner` uses ClassGraph to scan one or more base packages recursively, selects concrete classes annotated with `@Component` (including non-static inner `@Component` classes whose enclosing class is also a `@Component`), ignores interfaces, abstract classes, enums, annotations, and local/anonymous classes, and returns a deduplicated set to `ComponentRegistry`.

### Constructor, Field, and Method Injection
`ObjectFactory` inspects non-synthetic declared constructors:
- **1 constructor, no `@Inject`**: selected automatically.
- **Multiple constructors, 1 `@Inject`**: the `@Inject` constructor is selected.
- **Multiple `@Inject` constructors** or **multiple constructors with no `@Inject`**: throws `InvalidComponentException`.

After constructor invocation, `ObjectFactory` injects any non-static, non-final `@Inject` fields and invokes any non-static `@Inject` methods/setters across the class hierarchy. `DependencyResolver` honors `@Qualifier` annotations on parameters, fields, and single-parameter setter methods, and also supports `container.getComponent(Type.class, "qualifier")`.

### Scopes & Initialization Modes
- **Singleton (`ScopeType.SINGLETON`, default)**: Cached in a `ConcurrentHashMap` and guarded by a `ReentrantLock` double-checked pattern so concurrent requests never produce duplicate instances. Singletons are created lazily on first `getComponent(...)` unless marked `@Eager` or initialized with `container.initialize(true)`.
- **Prototype (`ScopeType.PROTOTYPE`)**: Creates a fresh instance on every request, performs constructor/member injection and `@PostConstruct`, and does not retain instances in the container for `@PreDestroy`.

### Circular Dependency Detection
During construction and member injection, the container tracks active types on a resolution stack. If a type already on the stack is requested again (via constructor, field, or method injection), `CircularDependencyException` is thrown immediately with the exact dependency cycle (e.g. `DirectA -> DirectB -> DirectA`).

### Lifecycle Hooks
- **`@PostConstruct`**: Executed right after constructor and member injection completes. Signature validation rejects `static` or parameterized methods with `InvalidComponentException`.
- **`@PreDestroy`**: Executed once per managed singleton when `container.close()` runs (including via `try-with-resources`), in **reverse initialization order**. Exceptions in one `@PreDestroy` hook are logged and never block subsequent components from shutting down. Once closed, the container rejects any further requests.

---

## 7. Building, Testing, and Running

### Build & Run Tests
```powershell
mvn clean test
```

### Package JAR
```powershell
mvn clean package
```

### Run the Demo Application
```powershell
mvn -q exec:java
```

---

## 8. Example Usage

```java
try (DependencyInjectionContainer container = new DependencyInjectionContainer()) {
    container.scan("com.example.application");
    container.initialize(); // or container.initialize(true) to pre-instantiate all singletons

    UserController controller = container.getComponent(UserController.class);
    controller.processUserWelcome("u-101");
} // Automatically invokes @PreDestroy in reverse initialization order
```
