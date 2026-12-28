package io.byteops.shadow;

import fixtures.ConstructorEnum;
import fixtures.ConstructorSuper;
import fixtures.ConstructorTarget;
import fixtures.FieldInheritanceTarget;
import fixtures.MarkerTargets;
import io.byteops.internal.exceptions.ModifyFormatException;
import io.byteops.modify.Constructor;
import io.byteops.modify.Modify;
import io.byteops.modify.Visible;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@code @Provide} repeats the target member as it is declared: the modifiers are compared before the marker
 * overlay is applied, and the markers relax the target afterwards, while the transform runs. The constructor
 * and {@code @Extend} field rules are checked against the target class the same way they are checked while
 * parsing.
 */
class ShadowCacheRegistryTest {

    @Test
    void provideFieldModifiersAreComparedBeforeMarkers() {
        assertDoesNotThrow(() -> ShadowCacheRegistry.validateProvideField(field(ProvidedMembers.class, "finalField"), MarkerTargets.class));
        assertDoesNotThrow(() -> ShadowCacheRegistry.validateProvideField(field(ProvidedMembers.class, "privateField"), MarkerTargets.class));
        assertDoesNotThrow(() -> ShadowCacheRegistry.validateProvideField(field(ProvidedMembers.class, "protectedField"), MarkerTargets.class));
    }

    @Test
    void provideFieldMarkersDoNotHideModifiersMismatch() {
        // `@Provide @Visible public int privateField` widens the target to public, but the declaration still has
        // to repeat the target as it is declared, so the mismatch is reported instead of being hidden.
        assertThrows(ModifyFormatException.class, () -> ShadowCacheRegistry.validateProvideField(field(WidenedMembers.class, "privateField"), MarkerTargets.class));
    }

    @Test
    void provideMethodModifiersAreComparedBeforeMarkers() {
        assertDoesNotThrow(() -> ShadowCacheRegistry.validateProvideMethod(method(ProvidedMembers.class, "privateMethod"), MarkerTargets.class));
    }

    @Test
    void provideMethodMarkersDoNotHideModifiersMismatch() {
        assertThrows(ModifyFormatException.class, () -> ShadowCacheRegistry.validateProvideMethod(method(WidenedMembers.class, "privateMethod"), MarkerTargets.class));
    }

    @Test
    void provideMethodAbstractDeclarationIsNotEquivalent() {
        // `@Provide public Vector add(Vector v) { ... }` and `@Provide public abstract Vector add(Vector v);`
        // are not the same declaration: the compiler marks a body-less method as abstract, and the abstract flag
        // is compared like any other modifier.
        ModifyFormatException error = assertThrows(ModifyFormatException.class,
                () -> ShadowCacheRegistry.validateProvideMethod(method(AbstractMembers.class, "packageMethod"), MarkerTargets.class));
        assertTrue(error.getMessage().contains("declared abstract"), error.getMessage());
    }

    @Test
    void provideMethodConcreteDeclarationMatchesTarget() {
        assertDoesNotThrow(() -> ShadowCacheRegistry.validateProvideMethod(method(ProvidedMembers.class, "packageMethod"), MarkerTargets.class));
    }

    @Test
    void provideMethodMismatchReportsBothModifierSets() {
        ModifyFormatException error = assertThrows(ModifyFormatException.class,
                () -> ShadowCacheRegistry.validateProvideMethod(method(WidenedMembers.class, "privateMethod"), MarkerTargets.class));
        assertTrue(error.getMessage().contains("privateMethod"), error.getMessage());
        assertTrue(error.getMessage().contains("declared public"), error.getMessage());
        assertTrue(error.getMessage().contains("target private"), error.getMessage());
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
        private final int finalField = 0;
        private int privateField;
        protected int protectedField;

        private int privateMethod() {
            return 0;
        }

        int packageMethod() {
            return 0;
        }
    }

    @SuppressWarnings("unused")
    private static class WidenedMembers {
        public int privateField;

        public int privateMethod() {
            return 0;
        }
    }

    @SuppressWarnings("unused")
    private abstract static class AbstractMembers {
        abstract int packageMethod();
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
