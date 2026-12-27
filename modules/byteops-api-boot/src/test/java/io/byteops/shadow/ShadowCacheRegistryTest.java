package io.byteops.shadow;

import fixtures.ConstructorEnum;
import fixtures.ConstructorSuper;
import fixtures.ConstructorTarget;
import fixtures.FieldInheritanceTarget;
import fixtures.MarkerTargets;
import io.byteops.internal.exceptions.ModifyFormatException;
import io.byteops.internal.format.marker.MarkerFlags;
import io.byteops.modify.Constructor;
import io.byteops.modify.Modify;
import io.byteops.modify.Visible;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * {@code @Provide} requires the source and the target member to declare the same modifiers, so the
 * target modifiers are compared after the marker overlay is applied. The constructor and {@code @Extend}
 * field rules are checked against the target class the same way they are checked while parsing.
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

    @Test
    void extendConstructorAcceptsNewSignatureAndMatchingSuperclass() {
        java.lang.reflect.Constructor<?> source = constructor(NewConstructorMixin.class, String.class);
        assertDoesNotThrow(() -> ShadowCacheRegistry.validateExtendConstructor(NewConstructorMixin.class, source, ConstructorTarget.class));
    }

    @Test
    void extendConstructorRejectsExistingSignature() {
        java.lang.reflect.Constructor<?> source = constructor(NewConstructorMixin.class, long.class);
        assertThrows(ModifyFormatException.class, () -> ShadowCacheRegistry.validateExtendConstructor(NewConstructorMixin.class, source, ConstructorTarget.class));
    }

    @Test
    void extendConstructorRejectsSuperclassMismatch() {
        java.lang.reflect.Constructor<?> source = constructor(WrongSuperclassConstructorMixin.class, String.class);
        assertThrows(ModifyFormatException.class, () -> ShadowCacheRegistry.validateExtendConstructor(WrongSuperclassConstructorMixin.class, source, ConstructorTarget.class));
    }

    @Test
    void extendConstructorRejectsInterfaceAnnotationAndEnumTargets() {
        java.lang.reflect.Constructor<?> source = constructor(NewConstructorMixin.class, String.class);
        assertThrows(ModifyFormatException.class, () -> ShadowCacheRegistry.validateExtendConstructor(NewConstructorMixin.class, source, Runnable.class));
        assertThrows(ModifyFormatException.class, () -> ShadowCacheRegistry.validateExtendConstructor(NewConstructorMixin.class, source, Override.class));
        assertThrows(ModifyFormatException.class, () -> ShadowCacheRegistry.validateExtendConstructor(NewConstructorMixin.class, source, ConstructorEnum.class));
    }

    @Test
    void markerConstructorMustExistInTarget() {
        java.lang.reflect.Constructor<?> existing = constructor(VisibleConstructorMixin.class);
        assertDoesNotThrow(() -> ShadowCacheRegistry.validateMarkerConstructor(existing, ConstructorTarget.class));

        java.lang.reflect.Constructor<?> missing = constructor(VisibleConstructorMixin.class, String.class);
        assertThrows(ModifyFormatException.class, () -> ShadowCacheRegistry.validateMarkerConstructor(missing, ConstructorTarget.class));
    }

    @Test
    void extendFieldRejectsNameThatAlreadyExists() {
        Field declared = field(ExtendFieldNames.class, "value");
        assertThrows(ModifyFormatException.class, () -> ShadowCacheRegistry.validateExtendField(declared, ConstructorTarget.class));

        Field free = field(ExtendFieldNames.class, "counter");
        assertDoesNotThrow(() -> ShadowCacheRegistry.validateExtendField(free, ConstructorTarget.class));
    }

    @Test
    void extendPublicFieldRejectsInheritedPublicField() {
        Field inheritedPublic = field(ExtendFieldNames.class, "inheritedPublic");
        assertThrows(ModifyFormatException.class, () -> ShadowCacheRegistry.validateExtendField(inheritedPublic, FieldInheritanceTarget.class));

        Field inheritedPrivate = field(ExtendFieldNames.class, "inheritedPrivate");
        assertDoesNotThrow(() -> ShadowCacheRegistry.validateExtendField(inheritedPrivate, FieldInheritanceTarget.class));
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

    private static java.lang.reflect.Constructor<?> constructor(Class<?> type, Class<?>... parameters) {
        try {
            return type.getDeclaredConstructor(parameters);
        } catch (NoSuchMethodException e) {
            throw new AssertionError(e);
        }
    }

    @Modify(ConstructorTarget.class)
    public abstract static class NewConstructorMixin {
        @Constructor
        public NewConstructorMixin(String text) {
        }

        @Constructor
        public NewConstructorMixin(long value) {
        }
    }

    @Modify(ConstructorTarget.class)
    public abstract static class WrongSuperclassConstructorMixin extends ConstructorSuper {
        @Constructor
        public WrongSuperclassConstructorMixin(String text) {
            super(0);
        }
    }

    @Modify(ConstructorTarget.class)
    public abstract static class VisibleConstructorMixin {
        @Visible
        VisibleConstructorMixin() {
        }

        @Visible
        VisibleConstructorMixin(String text) {
        }
    }

    @SuppressWarnings("unused")
    private static class ExtendFieldNames {
        private int value;
        private int counter;
        public int inheritedPublic;
        private int inheritedPrivate;
    }
}
