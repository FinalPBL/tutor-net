package com.tutornet.socialcontent.platform.idempotency;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Explicitly opts one HTTP mutation operation into platform idempotency.
 *
 * <p>The value is a stable, server-defined operation scope. It must not be derived from client input.
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface IdempotentOperation {
    String value();
}
