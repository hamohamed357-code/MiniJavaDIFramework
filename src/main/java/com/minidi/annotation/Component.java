package com.minidi.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a class as a managed component eligible for automatic discovery and registration.
 * Uses singleton scope by default unless overridden with {@link Scope}.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface Component {

    /**
     * Optional component name used as a qualifier when multiple implementations exist.
     */
    String value() default "";
}
