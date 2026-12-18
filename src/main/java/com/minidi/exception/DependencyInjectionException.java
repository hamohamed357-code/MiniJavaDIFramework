package com.minidi.exception;

/**
 * Base runtime exception for all errors raised by the Mini DI framework.
 */
public class DependencyInjectionException extends RuntimeException {

    public DependencyInjectionException(String message) {
        super(message);
    }

    public DependencyInjectionException(String message, Throwable cause) {
        super(message, cause);
    }
}
