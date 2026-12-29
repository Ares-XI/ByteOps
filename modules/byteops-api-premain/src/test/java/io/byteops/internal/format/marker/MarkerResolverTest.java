package io.byteops.internal.format.marker;

import io.byteops.internal.asm.TestClasses;
import io.byteops.modify.Mutable;
import io.byteops.modify.Visible;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MarkerResolverTest {

    @Test
    void resolvesMutableOnFieldMethodAndClass() {
        assertMutable(MarkerResolver.resolve(TestClasses.field(Marked.class, "mutableField")));
        assertMutable(MarkerResolver.resolve(TestClasses.method(Marked.class, "mutableMethod")));
        assertMutable(MarkerResolver.resolve(TestClasses.info(MutableType.class)));
    }

    @Test
    void resolvesVisibleOnFieldMethodAndClass() {
        assertVisible(MarkerResolver.resolve(TestClasses.field(Marked.class, "visibleField")));
        assertVisible(MarkerResolver.resolve(TestClasses.method(Marked.class, "visibleMethod")));
        assertVisible(MarkerResolver.resolve(TestClasses.info(VisibleType.class)));
    }

    @Test
    void resolvesVisibleOnConstructor() {
        assertVisible(MarkerResolver.resolve(TestClasses.constructor(Marked.class)));
        assertTrue(MarkerResolver.resolve(TestClasses.constructor(PlainType.class)).isEmpty());
    }

    @Test
    void combinesBothMarkers() {
        MarkerFlags flags = MarkerResolver.resolve(TestClasses.field(Marked.class, "mutableAndVisibleField"));
        assertEquals(Opcodes.ACC_PUBLIC, flags.add());
        assertEquals(Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED | Opcodes.ACC_FINAL, flags.remove());
    }

    @Test
    void elementWithoutMarkersProducesEmptyFlags() {
        assertTrue(MarkerResolver.resolve(TestClasses.field(Marked.class, "plainField")).isEmpty());
        assertTrue(MarkerResolver.resolve(TestClasses.method(Marked.class, "plainMethod")).isEmpty());
        assertTrue(MarkerResolver.resolve(TestClasses.info(PlainType.class)).isEmpty());
        assertTrue(MarkerResolver.resolve(null).isEmpty());
    }

    private static void assertMutable(MarkerFlags flags) {
        assertEquals(0, flags.add());
        assertEquals(Opcodes.ACC_FINAL, flags.remove());
    }

    private static void assertVisible(MarkerFlags flags) {
        assertEquals(Opcodes.ACC_PUBLIC, flags.add());
        assertEquals(Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED, flags.remove());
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
