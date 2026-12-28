package io.byteops.shadow;

import fixtures.ConstructorEnum;
import fixtures.ConstructorSuper;
import fixtures.ConstructorTarget;
import fixtures.FieldInheritanceTarget;
import fixtures.MarkerTargets;
import io.byteops.internal.asm.ClassInfo;
import io.byteops.internal.asm.FieldInfo;
import io.byteops.internal.asm.MethodInfo;
import io.byteops.internal.asm.TestClasses;
import io.byteops.internal.exceptions.ModifyFormatException;
import io.byteops.internal.format.validation.ModifyValidator;
import io.byteops.modify.Constructor;
import io.byteops.modify.Modify;
import io.byteops.modify.Visible;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@code @Provide} repeats the target member as it is declared: the modifiers are compared before the marker
 * overlay is applied, and the markers relax the target afterwards, while the transform runs. The constructor
 * and {@code @Extend} field rules are checked against the target class the same way they are checked while
 * parsing. Both sides come from bytecode: the modify class and the target are never loaded.
 */
class ModifyValidatorTest {
    private static final ClassInfo TARGETS = TestClasses.info(MarkerTargets.class);

    @BeforeAll
    static void installClassParser() {
        ShadowClassParser.init();
    }

    @Test
    void provideFieldModifiersAreComparedBeforeMarkers() {
        assertDoesNotThrow(() -> ModifyValidator.validateProvideField(field(ProvidedMembers.class, "finalField"), TARGETS));
        assertDoesNotThrow(() -> ModifyValidator.validateProvideField(field(ProvidedMembers.class, "privateField"), TARGETS));
        assertDoesNotThrow(() -> ModifyValidator.validateProvideField(field(ProvidedMembers.class, "protectedField"), TARGETS));
    }

    @Test
    void provideFieldMarkersDoNotHideModifiersMismatch() {
        // `@Provide @Visible public int privateField` widens the target to public, but the declaration still has
        // to repeat the target as it is declared, so the mismatch is reported instead of being hidden.
        assertThrows(ModifyFormatException.class, () -> ModifyValidator.validateProvideField(field(WidenedMembers.class, "privateField"), TARGETS));
    }

    @Test
    void provideMethodModifiersAreComparedBeforeMarkers() {
        assertDoesNotThrow(() -> ModifyValidator.validateProvideMethod(method(ProvidedMembers.class, "privateMethod"), TARGETS));
    }

    @Test
    void provideMethodMarkersDoNotHideModifiersMismatch() {
        assertThrows(ModifyFormatException.class, () -> ModifyValidator.validateProvideMethod(method(WidenedMembers.class, "privateMethod"), TARGETS));
    }

    @Test
    void provideMethodAbstractDeclarationIsNotEquivalent() {
        // `@Provide public Vector add(Vector v) { ... }` and `@Provide public abstract Vector add(Vector v);`
        // are not the same declaration: the compiler marks a body-less method as abstract, and the abstract flag
        // is compared like any other modifier.
        ModifyFormatException error = assertThrows(ModifyFormatException.class,
                () -> ModifyValidator.validateProvideMethod(method(AbstractMembers.class, "packageMethod"), TARGETS));
        assertTrue(error.getMessage().contains("declared abstract"), error.getMessage());
    }

    @Test
    void provideMethodConcreteDeclarationMatchesTarget() {
        assertDoesNotThrow(() -> ModifyValidator.validateProvideMethod(method(ProvidedMembers.class, "packageMethod"), TARGETS));
    }

    @Test
    void provideMethodMismatchReportsBothModifierSets() {
        ModifyFormatException error = assertThrows(ModifyFormatException.class,
                () -> ModifyValidator.validateProvideMethod(method(WidenedMembers.class, "privateMethod"), TARGETS));
        assertTrue(error.getMessage().contains("privateMethod"), error.getMessage());
        assertTrue(error.getMessage().contains("declared public"), error.getMessage());
        assertTrue(error.getMessage().contains("target private"), error.getMessage());
    }

    @Test
    void extendConstructorAcceptsNewSignatureAndMatchingSuperclass() {
        MethodInfo source = TestClasses.constructor(NewConstructorMixin.class, String.class);
        assertDoesNotThrow(() -> ModifyValidator.validateExtendConstructor(TestClasses.info(NewConstructorMixin.class), source, TestClasses.info(ConstructorTarget.class)));
    }

    @Test
    void extendConstructorRejectsExistingSignature() {
        MethodInfo source = TestClasses.constructor(NewConstructorMixin.class, long.class);
        assertThrows(ModifyFormatException.class, () -> ModifyValidator.validateExtendConstructor(TestClasses.info(NewConstructorMixin.class), source, TestClasses.info(ConstructorTarget.class)));
    }

    @Test
    void extendConstructorRejectsSuperclassMismatch() {
        MethodInfo source = TestClasses.constructor(WrongSuperclassConstructorMixin.class, String.class);
        assertThrows(ModifyFormatException.class, () -> ModifyValidator.validateExtendConstructor(TestClasses.info(WrongSuperclassConstructorMixin.class), source, TestClasses.info(ConstructorTarget.class)));
    }

    @Test
    void extendConstructorRejectsInterfaceAnnotationAndEnumTargets() {
        ClassInfo mixin = TestClasses.info(NewConstructorMixin.class);
        MethodInfo source = TestClasses.constructor(NewConstructorMixin.class, String.class);
        assertThrows(ModifyFormatException.class, () -> ModifyValidator.validateExtendConstructor(mixin, source, TestClasses.info(Runnable.class)));
        assertThrows(ModifyFormatException.class, () -> ModifyValidator.validateExtendConstructor(mixin, source, TestClasses.info(Override.class)));
        assertThrows(ModifyFormatException.class, () -> ModifyValidator.validateExtendConstructor(mixin, source, TestClasses.info(ConstructorEnum.class)));
    }

    @Test
    void markerConstructorMustExistInTarget() {
        ClassInfo target = TestClasses.info(ConstructorTarget.class);
        MethodInfo existing = TestClasses.constructor(VisibleConstructorMixin.class);
        assertDoesNotThrow(() -> ModifyValidator.validateMarkerConstructor(existing, target));

        MethodInfo missing = TestClasses.constructor(VisibleConstructorMixin.class, String.class);
        assertThrows(ModifyFormatException.class, () -> ModifyValidator.validateMarkerConstructor(missing, target));
    }

    @Test
    void extendFieldRejectsNameThatAlreadyExists() {
        ClassInfo target = TestClasses.info(ConstructorTarget.class);
        FieldInfo declared = field(ExtendFieldNames.class, "value");
        assertThrows(ModifyFormatException.class, () -> ModifyValidator.validateExtendField(declared, target));

        FieldInfo free = field(ExtendFieldNames.class, "counter");
        assertDoesNotThrow(() -> ModifyValidator.validateExtendField(free, target));
    }

    @Test
    void extendPublicFieldRejectsInheritedPublicField() {
        ClassInfo target = TestClasses.info(FieldInheritanceTarget.class);
        FieldInfo inheritedPublic = field(ExtendFieldNames.class, "inheritedPublic");
        assertThrows(ModifyFormatException.class, () -> ModifyValidator.validateExtendField(inheritedPublic, target));

        FieldInfo inheritedPrivate = field(ExtendFieldNames.class, "inheritedPrivate");
        assertDoesNotThrow(() -> ModifyValidator.validateExtendField(inheritedPrivate, target));
    }

    private static FieldInfo field(Class<?> type, String name) {
        return TestClasses.field(type, name);
    }

    private static MethodInfo method(Class<?> type, String name) {
        return TestClasses.method(type, name);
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
