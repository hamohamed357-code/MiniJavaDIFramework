package com.minidi.annotation;

/**
 * Supported lifecycle scopes for managed components.
 */
public enum ScopeType {
    /**
     * Single shared instance per container (default).
     */
    SINGLETON,

    /**
     * New instance created on every container lookup or injection.
     */
    PROTOTYPE
}
