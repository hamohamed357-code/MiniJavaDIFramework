package com.minidi.demo.service;

import com.minidi.annotation.Component;
import com.minidi.annotation.PostConstruct;
import com.minidi.annotation.PreDestroy;

/**
 * Simulates sending user notifications in the demo application.
 */
@Component
public class NotificationService {

    @PostConstruct
    public void initialize() {
        System.out.println("[NotificationService] Notification channel ready.");
    }

    public void sendNotification(String recipientInfo, String message) {
        System.out.println("[NotificationService] Sending notification to " + recipientInfo + ": " + message);
    }

    @PreDestroy
    public void shutdown() {
        System.out.println("[NotificationService] Notification channel closed.");
    }
}
