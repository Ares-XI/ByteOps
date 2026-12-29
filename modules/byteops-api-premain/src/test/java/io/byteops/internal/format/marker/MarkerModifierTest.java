package io.byteops.internal.format.marker;

import fixtures.ConstructorTarget;
import fixtures.FinalFixture;
import fixtures.MarkerTargets;
import io.byteops.internal.exceptions.ModifyFormatException;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InnerClassNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MarkerModifierTest {
    private static final MarkerFlags MUTABLE = new MarkerFlags(0, Opcodes.ACC_FINAL);
    private static final MarkerFlags VISIBLE = new MarkerFlags(Opcodes.ACC_PUBLIC, Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED);

    @Test
    void removesFinalFromExistingField() throws Exception {
        FieldNode field = field(apply(MarkerTargets.class, MarkerTarget.ofField("finalField", "I", MUTABLE)), "finalField");
        assertEquals(0, field.access & Opcodes.ACC_FINAL);
        assertNotEquals(0, field.access & Opcodes.ACC_PRIVATE);
    }

    @Test
    void dropsConstantValueWhenFinalIsRemoved() throws Exception {
        byte[] original = readClassBytes(MarkerTargets.class);
        assertNotNull(field(original, "CONSTANT").value);

        byte[] modified = modifier(MarkerTarget.ofField("CONSTANT", "I", MUTABLE)).modify(original);

        FieldNode constant = field(modified, "CONSTANT");
        assertEquals(0, constant.access & Opcodes.ACC_FINAL);
        assertNotEquals(0, constant.access & Opcodes.ACC_STATIC);
        assertNull(constant.value);
    }

    @Test
    void makesPrivateFieldPublic() throws Exception {
        FieldNode field = field(apply(MarkerTargets.class, MarkerTarget.ofField("privateField", "I", VISIBLE)), "privateField");
        assertNotEquals(0, field.access & Opcodes.ACC_PUBLIC);
        assertEquals(0, field.access & (Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED));
    }

    @Test
    void appliesBothMarkersToSameField() throws Exception {
        MarkerFlags both = new MarkerFlags(VISIBLE.add(), VISIBLE.remove() | MUTABLE.remove());
        FieldNode field = field(apply(MarkerTargets.class, MarkerTarget.ofField("privateFinalField", "I", both)), "privateFinalField");
        assertNotEquals(0, field.access & Opcodes.ACC_PUBLIC);
        assertEquals(0, field.access & (Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED | Opcodes.ACC_FINAL));
    }

    @Test
    void makesPrivateMethodPublicAndRemovesFinalFromMethod() throws Exception {
        byte[] modified = apply(MarkerTargets.class,
                MarkerTarget.ofMethod("privateMethod", "()I", VISIBLE),
                MarkerTarget.ofMethod("finalMethod", "()I", MUTABLE));

        MethodNode privateMethod = method(modified, "privateMethod");
        assertNotEquals(0, privateMethod.access & Opcodes.ACC_PUBLIC);
        assertEquals(0, privateMethod.access & Opcodes.ACC_PRIVATE);

        MethodNode finalMethod = method(modified, "finalMethod");
        assertEquals(0, finalMethod.access & Opcodes.ACC_FINAL);
        assertNotEquals(0, finalMethod.access & Opcodes.ACC_PUBLIC);
    }

    @Test
    void makesPrivateConstructorPublic() throws Exception {
        MethodNode constructor = method(apply(ConstructorTarget.class, MarkerTarget.ofMethod("<init>", "()V", VISIBLE)), "<init>", "()V");
        assertNotEquals(0, constructor.access & Opcodes.ACC_PUBLIC);
        assertEquals(0, constructor.access & (Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED));
    }

    @Test
    void makesProtectedConstructorPublic() throws Exception {
        MethodNode constructor = method(apply(ConstructorTarget.class, MarkerTarget.ofMethod("<init>", "(J)V", VISIBLE)), "<init>", "(J)V");
        assertNotEquals(0, constructor.access & Opcodes.ACC_PUBLIC);
        assertEquals(0, constructor.access & (Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED));
    }

    @Test
    void missingConstructorIsRejected() throws Exception {
        MarkerModifier modifier = modifier(MarkerTarget.ofMethod("<init>", "(Ljava/lang/String;)V", VISIBLE));
        byte[] original = readClassBytes(ConstructorTarget.class);
        assertThrows(ModifyFormatException.class, () -> modifier.modify(original));
    }

    @Test
    void removesFinalFromClass() throws Exception {
        ClassNode node = read(apply(FinalFixture.class, MarkerTarget.ofClass(MUTABLE)));
        assertEquals(0, node.access & Opcodes.ACC_FINAL);
        assertNotEquals(0, node.access & Opcodes.ACC_PUBLIC);
    }

    @Test
    void makesNestedClassPublic() throws Exception {
        Class<?> hidden = Class.forName("fixtures.PrivateNestedFixture$Hidden");

        ClassNode node = read(apply(hidden, MarkerTarget.ofClass(VISIBLE)));

        assertNotEquals(0, node.access & Opcodes.ACC_PUBLIC);
        assertEquals(0, node.access & (Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED));

        InnerClassNode entry = innerClassEntry(node, hidden);
        assertNotEquals(0, entry.access & Opcodes.ACC_PUBLIC);
        assertEquals(0, entry.access & (Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED));
    }

    @Test
    void alreadyReachedStateIsNoOp() throws Exception {
        byte[] original = readClassBytes(MarkerTargets.class);
        int fieldAccess = field(original, "privateField").access;
        int methodAccess = method(original, "plainMethod").access;

        byte[] modified = apply(MarkerTargets.class,
                MarkerTarget.ofField("privateField", "I", MUTABLE),
                MarkerTarget.ofMethod("plainMethod", "()I", VISIBLE));

        assertEquals(fieldAccess, field(modified, "privateField").access);
        assertEquals(methodAccess, method(modified, "plainMethod").access);
    }

    @Test
    void missingMemberIsRejected() throws Exception {
        MarkerModifier modifier = modifier(MarkerTarget.ofField("absent", "I", MUTABLE));
        byte[] original = readClassBytes(MarkerTargets.class);
        assertThrows(ModifyFormatException.class, () -> modifier.modify(original));
    }

    @Test
    void emptyModifierReturnsInputBytes() throws Exception {
        byte[] original = readClassBytes(MarkerTargets.class);
        assertSame(original, MarkerModifier.EMPTY.modify(original));
        assertTrue(MarkerModifier.EMPTY.isEmpty());
    }

    private static byte[] apply(Class<?> type, MarkerTarget... targets) throws Exception {
        return modifier(targets).modify(readClassBytes(type));
    }

    private static MarkerModifier modifier(MarkerTarget... targets) {
        return new MarkerModifier(Arrays.asList(targets));
    }

    private static ClassNode read(byte[] classBytes) {
        ClassNode node = new ClassNode();
        new ClassReader(classBytes).accept(node, ClassReader.SKIP_FRAMES);
        return node;
    }

    private static InnerClassNode innerClassEntry(ClassNode node, Class<?> type) {
        String name = type.getName().replace('.', '/');
        for (InnerClassNode entry : node.innerClasses) if (name.equals(entry.name)) return entry;
        throw new AssertionError("inner class entry not found: " + name);
    }

    private static FieldNode field(byte[] classBytes, String name) {
        for (FieldNode field : read(classBytes).fields) if (field.name.equals(name)) return field;
        throw new AssertionError("field not found: " + name);
    }

    private static MethodNode method(byte[] classBytes, String name) {
        for (MethodNode method : read(classBytes).methods) if (method.name.equals(name)) return method;
        throw new AssertionError("method not found: " + name);
    }

    private static MethodNode method(byte[] classBytes, String name, String descriptor) {
        for (MethodNode method : read(classBytes).methods) if (method.name.equals(name) && method.desc.equals(descriptor)) return method;
        throw new AssertionError("method not found: " + name + descriptor);
    }

    private static byte[] readClassBytes(Class<?> type) throws Exception {
        String path = type.getName().replace('.', '/') + ".class";
        try (InputStream input = type.getClassLoader().getResourceAsStream(path)) {
            assertNotNull(input, path);
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int read;
            while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
            return output.toByteArray();
        }
    }
}
