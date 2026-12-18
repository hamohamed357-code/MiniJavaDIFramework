package com.minidi.demo.service;

import com.minidi.annotation.Component;
import com.minidi.annotation.Inject;
import com.minidi.annotation.PostConstruct;
import com.minidi.annotation.PreDestroy;
import com.minidi.demo.repository.DatabaseRepository;

/**
 * Business service responsible for retrieving and formatting user details.
 */
@Component
public class UserService {

    private final DatabaseRepository repository;

    @Inject
    public UserService(DatabaseRepository repository) {
        this.repository = repository;
    }

    @PostConstruct
    public void initialize() {
        System.out.println("[UserService] Initialized with repository: " + repository.getClass().getSimpleName());
    }

    public String getUserProfile(String userId) {
        return repository.findUserById(userId)
                .orElse("Unknown User (" + userId + ")");
    }

    @PreDestroy
    public void shutdown() {
        System.out.println("[UserService] Shutting down.");
    }
}
