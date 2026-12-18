package com.minidi.demo;

import com.minidi.container.DependencyInjectionContainer;
import com.minidi.demo.controller.UserController;
import com.minidi.demo.service.UserService;

/**
 * Demo application showcasing automatic component scanning, constructor injection,
 * singleton identity, and container lifecycle management.
 */
public class Application {

    public static void main(String[] args) {
        System.out.println("=== Mini Java DI Framework Demo ===");

        try (DependencyInjectionContainer container = new DependencyInjectionContainer()) {
            container.scan("com.minidi.demo");
            container.initialize();

            System.out.println("Registered components: " + container.getRegisteredComponents().size());

            UserController controller = container.getComponent(UserController.class);
            controller.processUserWelcome("u-101");

            UserController sameController = container.getComponent(UserController.class);
            UserService directUserService = container.getComponent(UserService.class);

            System.out.println("Singleton check (UserController): " + (controller == sameController));
            System.out.println("Singleton check (shared UserService): "
                    + (controller.getUserService() == directUserService));

            System.out.println("Closing container (expect @PreDestroy in reverse initialization order)...");
        }

        System.out.println("=== Demo Complete ===");
    }
}
