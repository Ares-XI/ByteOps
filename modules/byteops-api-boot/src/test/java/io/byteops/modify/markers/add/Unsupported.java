package io.byteops.modify.markers.add;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Test-only marker whose name does not map to any {@code Opcodes.ACC_*} flag, used to verify that
 * unknown markers are rejected instead of being ignored.
 */
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
public @interface Unsupported {
}
