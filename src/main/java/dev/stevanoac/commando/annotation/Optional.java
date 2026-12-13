package dev.stevanoac.commando.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a trailing argument parameter as optional. When the sender leaves it out, the handler
 * receives {@code null}, so use a boxed or object type (e.g. {@code Integer}, {@code Player}).
 * Optional parameters still get tab-completion from their adapter.
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
public @interface Optional {
}
