package io.byteops.internal.format.marker;

import io.byteops.modify.Mutable;
import io.byteops.modify.Visible;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MarkerResolverTest {

    @Test
    void resolvesMutableOnFieldMethodAndClass() {
        assertMutable(MarkerResolver.resolve(field(Marked.class, "mutableField")));
        assertMutable(MarkerResolver.resolve(method(Marked.class, "mutableMethod")));
        assertMutable(MarkerResolver.resolve(MutableType.class));
    }

    @Test
    void resolvesVisibleOnFieldMethodAndClass() {
        assertVisible(MarkerResolver.resolve(field(Marked.class, "visibleField")));
        assertVisible(MarkerResolver.resolve(method(Marked.class, "visibleMethod")));
        assertVisible(MarkerResolver.resolve(VisibleType.class));
    }

    @Test
    void resolvesVisibleOnConstructor() {
        assertVisible(MarkerResolver.resolve(constructor(Marked.class)));
        assertTrue(MarkerResolver.resolve(constructor(PlainType.class)).isEmpty());
    }

    @Test
    void combinesBothMarkers() {
        MarkerFlags flags = MarkerResolver.resolve(field(Marked.class, "mutableAndVisibleField"));
        assertEquals(Opcodes.ACC_PUBLIC, flags.add());
        assertEquals(Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED | Opcodes.ACC_FINAL, flags.remove());
    }

    @Test
    void elementWithoutMarkersProducesEmptyFlags() {
        assertTrue(MarkerResolver.resolve(field(Marked.class, "plainField")).isEmpty());
        assertTrue(MarkerResolver.resolve(method(Marked.class, "plainMethod")).isEmpty());
        assertTrue(MarkerResolver.resolve(PlainType.class).isEmpty());
    }

    private static void assertMutable(MarkerFlags flags) {
        assertEquals(0, flags.add());
        assertEquals(Opcodes.ACC_FINAL, flags.remove());
    }

    private static void assertVisible(MarkerFlags flags) {
        assertEquals(Opcodes.ACC_PUBLIC, flags.add());
        assertEquals(Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED, flags.remove());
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

    private static Constructor<?> constructor(Class<?> type) {
        try {
            return type.getDeclaredConstructor();
        } catch (NoSuchMethodException e) {
            throw new AssertionError(e);
        }
    }

    @Mutable
    private static class MutableType {
    }

    @Visible
    private static class VisibleType {
    }

    private static class PlainType {
    }

    @SuppressWarnings("unused")
    private static class Marked {
        @Mutable private int mutableField;
        @Visible private int visibleField;
        @Mutable @Visible private int mutableAndVisibleField;
        private int plainField;

        @Visible
        Marked() {
        }

        @Mutable
        void mutableMethod() {
        }

        @Visible
        void visibleMethod() {
        }

        void plainMethod() {
        }
    }
}
