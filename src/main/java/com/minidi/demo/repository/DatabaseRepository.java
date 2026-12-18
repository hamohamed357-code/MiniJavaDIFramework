package com.minidi.demo.repository;

import com.minidi.annotation.Component;
import com.minidi.annotation.PostConstruct;
import com.minidi.annotation.PreDestroy;

import java.util.Map;
import java.util.Optional;

/**
 * Simulates database access for user records in the demo application.
 */
@Component
public class DatabaseRepository {

    private final Map<String, String> userStore = Map.of(
            "u-101", "Alice Johnson (alice@example.com)",
            "u-102", "Bob Smith (bob@example.com)"
    );

    @PostConstruct
    public void connect() {
        System.out.println("[DatabaseRepository] Connection pool initialized.");
    }

    public Optional<String> findUserById(String userId) {
        System.out.println("[DatabaseRepository] Querying database for user ID: " + userId);
        return Optional.ofNullable(userStore.get(userId));
    }

    @PreDestroy
    public void disconnect() {
        System.out.println("[DatabaseRepository] Connection pool closed.");
    }
}
