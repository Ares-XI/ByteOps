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
    private static final MarkerFlags MUTABLE = new MarkerFlags(0, Opcodes.ACC_FINAL);
    private static final MarkerFlags VISIBLE = new MarkerFlags(Opcodes.ACC_PUBLIC, Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED);

    @Test
    void provideFieldFinalIsComparedAfterMarkers() {
        Field provided = field(ProvidedMembers.class, "finalField");
        assertDoesNotThrow(() -> ShadowCacheRegistry.validateProvideField(provided, MarkerTargets.class, MUTABLE));
        assertThrows(ModifyFormatException.class, () -> ShadowCacheRegistry.validateProvideField(provided, MarkerTargets.class, MarkerFlags.EMPTY));
    }

    @Test
    void provideFieldVisibilityIsComparedAfterMarkers() {
        Field provided = field(ProvidedMembers.class, "privateField");
        assertDoesNotThrow(() -> ShadowCacheRegistry.validateProvideField(provided, MarkerTargets.class, VISIBLE));
        assertThrows(ModifyFormatException.class, () -> ShadowCacheRegistry.validateProvideField(provided, MarkerTargets.class, MarkerFlags.EMPTY));
    }

    @Test
    void provideMethodVisibilityIsComparedAfterMarkers() {
        Method provided = method(ProvidedMembers.class, "privateMethod");
        assertDoesNotThrow(() -> ShadowCacheRegistry.validateProvideMethod(provided, MarkerTargets.class, VISIBLE));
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
        public int privateField;

        public int privateMethod() {
            return 0;
        }
    }
}
