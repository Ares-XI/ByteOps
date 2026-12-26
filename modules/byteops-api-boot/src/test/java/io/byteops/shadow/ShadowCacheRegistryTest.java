package io.byteops.shadow;

import fixtures.MarkerTargets;
import io.byteops.internal.exceptions.ModifyFormatException;
import io.byteops.internal.format.marker.MarkerFlags;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * {@code @Provide} requires the source and the target member to declare the same modifiers, so the
 * target modifiers are compared after the marker overlay is applied.
 */
class ShadowCacheRegistryTest {

    @Test
    void provideFieldValidationAppliesMarkersBeforeComparison() {
        Field provided = field(ProvidedMembers.class, "finalField");
        assertDoesNotThrow(() -> ShadowCacheRegistry.validateProvideField(provided, MarkerTargets.class, new MarkerFlags(0, Opcodes.ACC_FINAL)));
        assertThrows(ModifyFormatException.class, () -> ShadowCacheRegistry.validateProvideField(provided, MarkerTargets.class, MarkerFlags.EMPTY));
    }

    @Test
    void provideMethodValidationAppliesMarkersBeforeComparison() {
        Method provided = method(ProvidedMembers.class, "synchronizedMethod");
        assertDoesNotThrow(() -> ShadowCacheRegistry.validateProvideMethod(provided, MarkerTargets.class, new MarkerFlags(0, Opcodes.ACC_SYNCHRONIZED)));
        assertThrows(ModifyFormatException.class, () -> ShadowCacheRegistry.validateProvideMethod(provided, MarkerTargets.class, MarkerFlags.EMPTY));
    }

    private static Field field(Class<?> type, String name) {
        try {
            return type.getDeclaredField(name);
        } catch (NoSuchFieldException e) {
            throw new AssertionError(e);
        }
    }

    private static Method method(Class<?> type, String name) {
        try {
            return type.getDeclaredMethod(name);
        } catch (NoSuchMethodException e) {
            throw new AssertionError(e);
        }
    }

    @SuppressWarnings("unused")
    private static class ProvidedMembers {
        private int finalField;

        public int synchronizedMethod() {
            return 0;
        }
    }
}
