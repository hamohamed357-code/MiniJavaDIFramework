package com.minidi.demo.controller;

import com.minidi.annotation.Component;
import com.minidi.annotation.Inject;
import com.minidi.annotation.PostConstruct;
import com.minidi.annotation.PreDestroy;
import com.minidi.demo.service.NotificationService;
import com.minidi.demo.service.UserService;

/**
 * Entry controller coordinating user lookup and notification dispatch using injected services.
 */
@Component
public class UserController {

    private final UserService userService;
    private final NotificationService notificationService;

    @Inject
    public UserController(UserService userService, NotificationService notificationService) {
        this.userService = userService;
        this.notificationService = notificationService;
    }

    @PostConstruct
    public void initialize() {
        System.out.println("[UserController] Ready to handle user requests.");
    }

    public void processUserWelcome(String userId) {
        String userProfile = userService.getUserProfile(userId);
        System.out.println("[UserController] Loaded user profile: " + userProfile);
        notificationService.sendNotification(userProfile, "Welcome to Mini Java DI Framework!");
    }

    public UserService getUserService() {
        return userService;
    }

    @PreDestroy
    public void shutdown() {
        System.out.println("[UserController] Shutting down.");
    }
}
