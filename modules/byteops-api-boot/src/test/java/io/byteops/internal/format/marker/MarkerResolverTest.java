package io.byteops.internal.format.marker;

import io.byteops.internal.exceptions.ModifyFormatException;
import io.byteops.modify.markers.add.Final;
import io.byteops.modify.markers.add.Synchronized;
import io.byteops.modify.markers.add.Synthetic;
import io.byteops.modify.markers.add.Transient;
import io.byteops.modify.markers.add.Unsupported;
import io.byteops.modify.markers.add.Volatile;
import io.byteops.modify.markers.remove.NonEnum;
import io.byteops.modify.markers.remove.NonFinal;
import io.byteops.modify.markers.remove.NonSynchronized;
import io.byteops.modify.markers.remove.NonSynthetic;
import io.byteops.modify.markers.remove.NonTransient;
import io.byteops.modify.markers.remove.NonVolatile;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MarkerResolverTest {

    @Test
    void resolvesAddMarkersOnField() {
        MarkerFlags flags = MarkerResolver.resolve(field(Resolved.class, "finalField"), MemberKind.FIELD);
        assertEquals(Opcodes.ACC_FINAL, flags.add());
        assertEquals(0, flags.remove());

        assertEquals(Opcodes.ACC_VOLATILE | Opcodes.ACC_TRANSIENT, MarkerResolver.resolve(field(Resolved.class, "shapedField"), MemberKind.FIELD).add());
        assertEquals(Opcodes.ACC_SYNTHETIC, MarkerResolver.resolve(field(Resolved.class, "syntheticField"), MemberKind.FIELD).add());
    }

    @Test
    void resolvesRemoveMarkersOnField() {
        assertEquals(Opcodes.ACC_FINAL, MarkerResolver.resolve(field(Resolved.class, "nonFinalField"), MemberKind.FIELD).remove());
        assertEquals(Opcodes.ACC_SYNTHETIC, MarkerResolver.resolve(field(Resolved.class, "nonSyntheticField"), MemberKind.FIELD).remove());
        assertEquals(Opcodes.ACC_TRANSIENT, MarkerResolver.resolve(field(Resolved.class, "nonTransientField"), MemberKind.FIELD).remove());
        assertEquals(Opcodes.ACC_VOLATILE, MarkerResolver.resolve(field(Resolved.class, "nonVolatileField"), MemberKind.FIELD).remove());
    }

    @Test
    void resolvesMarkersOnMethod() {
        assertEquals(Opcodes.ACC_SYNCHRONIZED, MarkerResolver.resolve(method(Resolved.class, "synchronizedMethod"), MemberKind.METHOD).add());
        assertEquals(Opcodes.ACC_SYNCHRONIZED, MarkerResolver.resolve(method(Resolved.class, "nonSynchronizedMethod"), MemberKind.METHOD).remove());
    }

    @Test
    void resolvesMarkersOnClass() {
        assertEquals(Opcodes.ACC_ENUM, MarkerResolver.resolve(EnumType.class, MemberKind.CLASS).remove());
        assertEquals(Opcodes.ACC_FINAL, MarkerResolver.resolve(NonFinalType.class, MemberKind.CLASS).remove());
    }

    @Test
    void markersOnAlreadyReachedStateAreAccepted() {
        MarkerFlags flags = MarkerResolver.resolve(field(Resolved.class, "finalField"), MemberKind.FIELD);
        assertEquals(Opcodes.ACC_FINAL, flags.add());
        assertEquals(0, flags.remove());
    }

    @Test
    void elementWithoutMarkersProducesEmptyFlags() {
        MarkerFlags flags = MarkerResolver.resolve(field(Resolved.class, "plainField"), MemberKind.FIELD);
        assertTrue(flags.isEmpty());
    }

    @Test
    void conflictingMarkersOnFieldAreRejected() {
        ModifyFormatException error = assertThrows(ModifyFormatException.class,
                () -> MarkerResolver.resolve(field(Resolved.class, "conflictingField"), MemberKind.FIELD));
        assertTrue(error.getMessage().contains("@Final"), error.getMessage());
        assertTrue(error.getMessage().contains("@NonFinal"), error.getMessage());
    }

    @Test
    void conflictingMarkersOnClassAreRejected() {
        assertThrows(ModifyFormatException.class, () -> MarkerResolver.resolve(ConflictingType.class, MemberKind.CLASS));
    }

    @Test
    void unknownMarkerIsRejected() {
        ModifyFormatException error = assertThrows(ModifyFormatException.class,
                () -> MarkerResolver.resolve(field(Resolved.class, "unsupportedField"), MemberKind.FIELD));
        assertTrue(error.getMessage().contains("@Unsupported"), error.getMessage());
    }

    @Test
    void rejectsFinalVolatileField() {
        assertThrows(ModifyFormatException.class,
                () -> MarkerResolver.validateAccess(MemberKind.FIELD, Opcodes.ACC_FINAL | Opcodes.ACC_VOLATILE, "fixtures.MarkerTargets.field"));
    }

    @Test
    void rejectsFinalAbstractClass() {
        assertThrows(ModifyFormatException.class,
                () -> MarkerResolver.validateAccess(MemberKind.CLASS, Opcodes.ACC_FINAL | Opcodes.ACC_ABSTRACT, "fixtures.MarkerTargets"));
    }

    @Test
    void rejectsAbstractSynchronizedMethod() {
        assertThrows(ModifyFormatException.class,
                () -> MarkerResolver.validateAccess(MemberKind.METHOD, Opcodes.ACC_ABSTRACT | Opcodes.ACC_SYNCHRONIZED, "fixtures.MarkerTargets.method()V"));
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

    @NonFinal
    private static class NonFinalType {
    }

    @NonEnum
    private enum EnumType {
        ONE
    }

    @Final
    @NonFinal
    private static class ConflictingType {
    }

    @SuppressWarnings("unused")
    private static class Resolved {
        @Final private int finalField;
        @Volatile @Transient private int shapedField;
        @Synthetic private int syntheticField;
        @NonFinal private int nonFinalField;
        @NonSynthetic private int nonSyntheticField;
        @NonTransient private int nonTransientField;
        @NonVolatile private int nonVolatileField;
        @Unsupported private int unsupportedField;
        @Final @NonFinal private int conflictingField;
        private int plainField;

        @Synchronized
        void synchronizedMethod() {
        }

        @NonSynchronized
        void nonSynchronizedMethod() {
        }
    }
}
