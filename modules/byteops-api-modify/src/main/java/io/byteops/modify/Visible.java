package io.byteops.modify;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Makes the target class, field or method {@code public}: adds {@code ACC_PUBLIC} and clears
 * {@code ACC_PRIVATE} / {@code ACC_PROTECTED}.
 *
 * <p>Applied to the class annotated by {@code @Modify}, to an {@code @Extend} member or to a
 * {@code @Provide} member. For {@code @Provide} the target is compared with the source after the
 * marker is applied, so the source declares the member as {@code public}.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.METHOD, ElementType.FIELD})
public @interface Visible {}
