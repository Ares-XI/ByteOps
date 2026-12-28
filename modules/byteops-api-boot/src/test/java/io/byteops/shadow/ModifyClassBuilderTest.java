package io.byteops.shadow;

import fixtures.MarkerTargets;
import fixtures.NeverLoadMixin;
import fixtures.ParserMixin;
import io.byteops.internal.asm.ClassInfo;
import io.byteops.internal.asm.TestClasses;
import io.byteops.internal.exceptions.ModifyFormatException;
import io.byteops.internal.format.ModifyClass;
import io.byteops.internal.format.ModifyClassBuilder;
import io.byteops.internal.instrumentation.AsmClassParser;
import io.byteops.modify.Extend;
import io.byteops.modify.Modify;
import io.byteops.modify.Provide;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The {@code @Modify} class is parsed from bytecode only: its static initializer never runs, and every
 * annotation, marker and member check works from {@code ClassInfo}. Invalid elements are reported one by one
 * and only the offending member is skipped.
 */
class ModifyClassBuilderTest {
    private static final ClassInfo TARGETS = TestClasses.info(MarkerTargets.class);

    @BeforeAll
    static void installClassParser() {
        ShadowClassParser.init();
    }

    @Test
    void buildsModifyClassWithoutLoadingIt() {
        List<Throwable> errors = new ArrayList<>();
        ModifyClassBuilder builder = new ModifyClassBuilder(AsmClassParser.getInstance(), errors::add);

        ModifyClass result = builder.build(TestClasses.info(NeverLoadMixin.class), name -> false);

        assertNotNull(result, "parse errors: " + errors);
        assertTrue(errors.isEmpty(), "parse errors: " + errors);
        assertEquals("fixtures/NeverLoadMixin", result.getModifyClassName());
        assertEquals("fixtures/MarkerTargets", result.getTarget().internalName());
        assertEquals(2, result.getProvideFields().length);

        // proof that the fixture really is a trap: loading it explodes, parsing it does not
        assertThrows(Throwable.class, () -> Class.forName(NeverLoadMixin.class.getName()));
    }

    @Test
    void buildsAllMemberKindsFromAnnotations() {
        List<Throwable> errors = new ArrayList<>();
        ModifyClassBuilder builder = new ModifyClassBuilder(AsmClassParser.getInstance(), errors::add);

        ModifyClass result = builder.build(TestClasses.info(ParserMixin.class), name -> false);

        assertNotNull(result, "parse errors: " + errors);
        assertTrue(errors.isEmpty(), "parse errors: " + errors);
        assertEquals(2, result.getProvideFields().length);
        assertEquals(1, result.getExtendMethods().length);
        assertEquals("extended", result.getExtendMethods()[0].methodInfo().name());
        assertEquals(2, result.getInjectors().length, "both @Inject methods are parsed");
        assertEquals("plainMethod", result.getInjectors()[0].injectData().method());
        assertEquals("()I", result.getInjectors()[0].injectData().descriptor());
        assertEquals(3, result.getInjectors()[0].getPriority());
        assertFalse(result.getMarkers().isEmpty(), "@Visible on the modify class becomes a class marker target");
    }

    @Test
    void reportsInvalidModifyClass() {
        List<Throwable> errors = new ArrayList<>();
        ModifyClassBuilder builder = new ModifyClassBuilder(AsmClassParser.getInstance(), errors::add);

        assertNull(builder.build(TestClasses.info(NotAbstractMixin.class), name -> false));
        assertTrue(errors.get(0) instanceof ModifyFormatException, String.valueOf(errors));
        assertTrue(errors.get(0).getMessage().contains("must be abstract"), errors.get(0).getMessage());

        errors.clear();
        assertNull(builder.build(TestClasses.info(NoModifyAnnotation.class), name -> false));
        assertTrue(errors.get(0).getMessage().contains("@Modify"), errors.get(0).getMessage());

        errors.clear();
        assertNull(builder.build(TestClasses.info(ParserMixin.class), name -> true));
        assertTrue(errors.get(0).getMessage().contains("already registered"), errors.get(0).getMessage());

        errors.clear();
        assertNull(builder.build(null, name -> false));
        assertTrue(errors.isEmpty(), "null metadata is skipped silently");
    }

    @Test
    void skipsInvalidMembersButKeepsValidOnes() {
        List<Throwable> errors = new ArrayList<>();
        ModifyClassBuilder builder = new ModifyClassBuilder(AsmClassParser.getInstance(), errors::add);

        ModifyClass result = builder.build(TestClasses.info(PartiallyInvalidMixin.class), name -> false);

        assertNotNull(result, "the class itself is valid: " + errors);
        assertEquals(1, result.getProvideFields().length, "only the valid @Provide field is kept");
        assertEquals("privateField", result.getProvideFields()[0].field().name());
        assertEquals(0, result.getExtendMethods().length, "the conflicting @Extend method is skipped");
        assertEquals(2, errors.size(), "two invalid members are reported: " + errors);
        assertTrue(errors.get(0).getMessage().contains("not found in target"), errors.get(0).getMessage());
        assertTrue(errors.get(1).getMessage().contains("already exists in target"), errors.get(1).getMessage());
    }

    @Test
    void targetMetadataMatchesTheRealTarget() {
        List<Throwable> errors = new ArrayList<>();
        ModifyClassBuilder builder = new ModifyClassBuilder(AsmClassParser.getInstance(), errors::add);

        ModifyClass result = builder.build(TestClasses.info(ParserMixin.class), name -> false);

        assertNotNull(result, "parse errors: " + errors);
        assertEquals(TARGETS.internalName(), result.getTarget().internalName());
        assertNotNull(result.getTarget().method("plainMethod", "()I"));
        assertNotNull(result.getTarget().field("privateField"));
    }

    @SuppressWarnings("unused")
    private static class NotAbstractMixin {
    }

    @SuppressWarnings("unused")
    private abstract static class NoModifyAnnotation {
    }

    @Modify(MarkerTargets.class)
    public abstract static class PartiallyInvalidMixin {
        @Provide
        private int privateField;

        @Provide
        public int missingInTarget;

        @Extend
        public int plainMethod() {
            return 1;
        }
    }
}
