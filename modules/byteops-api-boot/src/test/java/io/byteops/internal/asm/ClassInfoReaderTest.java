package io.byteops.internal.asm;

import fixtures.FieldInheritanceTarget;
import fixtures.MarkerTargets;
import fixtures.ParserMixin;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Class metadata is read from class bytes: annotations of the class, fields, methods and parameters, the
 * hierarchy lookups and the access flags - without reflection on the parsed class.
 */
class ClassInfoReaderTest {
    private static final String MODIFY = "Lio/byteops/modify/Modify;";
    private static final String VISIBLE = "Lio/byteops/modify/Visible;";
    private static final String MUTABLE = "Lio/byteops/modify/Mutable;";
    private static final String PROVIDE = "Lio/byteops/modify/Provide;";
    private static final String EXTEND = "Lio/byteops/modify/Extend;";
    private static final String INJECT = "Lio/byteops/modify/Inject;";
    private static final String ARG = "Lio/byteops/modify/Arg;";
    private static final String LOCAL = "Lio/byteops/modify/Local;";

    @Test
    void readsClassHeaderAndAnnotations() {
        ClassInfo info = TestClasses.info(ParserMixin.class);

        assertEquals("fixtures/ParserMixin", info.internalName());
        assertEquals("fixtures.ParserMixin", info.binaryName());
        assertEquals("fixtures/MarkerTargets", info.superName());
        assertTrue(info.isAbstract());
        assertFalse(info.isInterface());
        assertFalse(info.isEnum());

        assertTrue(info.hasAnnotation(MODIFY));
        assertTrue(info.hasAnnotation(VISIBLE));
        assertEquals(Type.getObjectType("fixtures/MarkerTargets"), info.annotation(MODIFY).type("value"));
        assertNull(info.annotation(EXTEND), "class is not annotated with @Extend");
    }

    @Test
    void readsFieldAnnotationsAndAccessFlags() {
        ClassInfo info = TestClasses.info(ParserMixin.class);
        FieldInfo field = info.field("privateField");

        assertNotNull(field);
        assertEquals("fixtures/ParserMixin", field.owner());
        assertEquals("I", field.desc());
        assertTrue(field.hasAnnotation(PROVIDE));
        assertTrue(field.hasAnnotation(MUTABLE));
        assertFalse(field.hasAnnotation(VISIBLE));
        assertEquals(Opcodes.ACC_PRIVATE, field.access() & (Opcodes.ACC_PUBLIC | Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED));
        assertFalse(field.isStatic());
    }

    @Test
    void readsMethodAnnotationsWithNestedValuesAndDefaults() {
        MethodInfo hook = TestClasses.method(ParserMixin.class, "hook", MarkerTargets.class, int.class);
        AnnotationData inject = hook.annotation(INJECT);

        assertNotNull(inject);
        AnnotationData reference = inject.nested("method");
        assertNotNull(reference);
        assertEquals("plainMethod", reference.string("method", null));
        assertEquals(Type.INT_TYPE, reference.type("result"));
        assertTrue(reference.array("parameters").isEmpty(), "default `parameters` is not stored in bytecode");

        assertEquals("RETURN", inject.enumName("at", null));
        assertEquals(3, inject.integer("priority", 0));
        assertEquals(1, inject.integer("index", 0));
        assertTrue(hook.isStatic());
    }

    @Test
    void defaultsAreAppliedForOmittedValues() {
        MethodInfo defaults = TestClasses.method(ParserMixin.class, "defaults", MarkerTargets.class);
        AnnotationData inject = defaults.annotation(INJECT);

        assertNotNull(inject);
        assertEquals("HEAD", inject.enumName("at", null));
        assertNull(inject.nested("method").type("result"), "default `void` is not stored in bytecode");
        assertEquals(0, inject.integer("priority", 0));
        assertEquals(0, inject.integer("index", 0));
    }

    @Test
    void readsParameterAnnotationsAndDescriptors() {
        MethodInfo hook = TestClasses.method(ParserMixin.class, "hook", MarkerTargets.class, int.class);
        List<ParameterInfo> parameters = hook.parameters();

        assertEquals(2, parameters.size());
        assertEquals("Lfixtures/MarkerTargets;", parameters.get(0).desc());
        assertEquals(0, parameters.get(0).annotation(ARG).integer("value", -1));
        assertNull(parameters.get(0).annotation(LOCAL), "@Arg and @Local are exclusive");
        assertEquals("I", parameters.get(1).desc());
        assertEquals(0, parameters.get(1).annotation(LOCAL).integer("value", -1));
        assertEquals(1, parameters.get(1).index());
    }

    @Test
    void findsMembersAndConstructors() {
        ClassInfo info = TestClasses.info(MarkerTargets.class);

        assertNotNull(info.field("privateField"));
        assertNotNull(info.method("packageMethod", "()I"));
        assertNull(info.method("packageMethod", "()V"), "methods are matched by name and descriptor");
        assertEquals(1, info.constructors().size());
    }

    @Test
    void hierarchyLookupFindsInheritedMembers() {
        ClassInfo target = TestClasses.info(FieldInheritanceTarget.class);
        MemberLookup.Resolver resolver = name -> TestClasses.info(typeOf(name));

        assertNull(MemberLookup.findDeclaredField(target, "inheritedPublic"));
        FieldInfo inherited = MemberLookup.findField(target, "inheritedPublic", resolver);
        assertNotNull(inherited);
        assertEquals("fixtures/FieldInheritanceSuper", inherited.owner());

        assertNull(MemberLookup.findDeclaredMethod(target, "toString", "()Ljava/lang/String;"));
        MethodInfo toString = MemberLookup.findMethod(target, "toString", "()Ljava/lang/String;", resolver);
        assertNotNull(toString, "java/lang/Object is read from system resources");
        assertEquals("java/lang/Object", toString.owner());
    }

    @Test
    void missingClassBytesAreSkippedInsteadOfFailing() {
        ClassInfo target = TestClasses.info(FieldInheritanceTarget.class);
        MemberLookup.Resolver empty = name -> null;

        // without the superclass bytes the inherited member cannot be found, but the lookup does not fail either
        assertNull(MemberLookup.findDeclaredField(target, "inheritedPublic"));
        assertNull(MemberLookup.findField(target, "inheritedPublic", empty));
        assertNull(MemberLookup.findMethod(target, "toString", "()Ljava/lang/String;", empty));
    }

    @Test
    void emptyBytecodeIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> ClassInfoReader.read(new byte[0]));
        assertThrows(IllegalArgumentException.class, () -> ClassInfoReader.read(null));
    }

    private static Class<?> typeOf(String internalName) {
        try {
            return Class.forName(internalName.replace('/', '.'));
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException(e);
        }
    }
}
