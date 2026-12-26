package io.byteops.internal.format.marker;

import fixtures.EnumFixture;
import fixtures.FinalFixture;
import fixtures.MarkerTargets;
import io.byteops.internal.exceptions.ModifyFormatException;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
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

    @Test
    void removesFinalFromExistingField() throws Exception {
        byte[] original = readClassBytes(MarkerTargets.class);
        assertNotEquals(0, field(original, "finalField").access & Opcodes.ACC_FINAL);

        byte[] modified = modifier(MarkerTarget.ofField("finalField", "I", new MarkerFlags(0, Opcodes.ACC_FINAL))).modify(original);

        FieldNode finalField = field(modified, "finalField");
        assertEquals(0, finalField.access & Opcodes.ACC_FINAL);
        assertNotEquals(0, finalField.access & Opcodes.ACC_PRIVATE);
    }

    @Test
    void dropsConstantValueWhenFinalIsRemoved() throws Exception {
        byte[] original = readClassBytes(MarkerTargets.class);
        assertNotNull(field(original, "CONSTANT").value);

        byte[] modified = modifier(MarkerTarget.ofField("CONSTANT", "I", new MarkerFlags(0, Opcodes.ACC_FINAL))).modify(original);

        FieldNode constant = field(modified, "CONSTANT");
        assertEquals(0, constant.access & Opcodes.ACC_FINAL);
        assertNotEquals(0, constant.access & Opcodes.ACC_STATIC);
        assertNull(constant.value);
    }

    @Test
    void addsAndRemovesSynchronizedOnExistingMethod() throws Exception {
        byte[] original = readClassBytes(MarkerTargets.class);

        byte[] added = modifier(MarkerTarget.ofMethod("plainMethod", "()I", new MarkerFlags(Opcodes.ACC_SYNCHRONIZED, 0))).modify(original);
        assertNotEquals(0, method(added, "plainMethod").access & Opcodes.ACC_SYNCHRONIZED);

        byte[] removed = modifier(MarkerTarget.ofMethod("synchronizedMethod", "()I", new MarkerFlags(0, Opcodes.ACC_SYNCHRONIZED))).modify(original);
        assertEquals(0, method(removed, "synchronizedMethod").access & Opcodes.ACC_SYNCHRONIZED);
    }

    @Test
    void removesEnumFlagFromClass() throws Exception {
        byte[] original = readClassBytes(EnumFixture.class);
        assertNotEquals(0, readNode(original).access & Opcodes.ACC_ENUM);

        byte[] modified = modifier(MarkerTarget.ofClass(new MarkerFlags(0, Opcodes.ACC_ENUM))).modify(original);

        assertEquals(0, readNode(modified).access & Opcodes.ACC_ENUM);
    }

    @Test
    void removesFinalFromClass() throws Exception {
        byte[] original = readClassBytes(FinalFixture.class);
        assertNotEquals(0, readNode(original).access & Opcodes.ACC_FINAL);

        byte[] modified = modifier(MarkerTarget.ofClass(new MarkerFlags(0, Opcodes.ACC_FINAL))).modify(original);

        assertEquals(0, readNode(modified).access & Opcodes.ACC_FINAL);
        assertNotEquals(0, readNode(modified).access & Opcodes.ACC_PUBLIC);
    }

    @Test
    void missingMemberIsRejected() throws Exception {
        MarkerModifier modifier = modifier(MarkerTarget.ofField("absent", "I", new MarkerFlags(0, Opcodes.ACC_FINAL)));
        byte[] original = readClassBytes(MarkerTargets.class);
        assertThrows(ModifyFormatException.class, () -> modifier.modify(original));
    }

    @Test
    void unusableAccessCombinationIsRejected() throws Exception {
        MarkerModifier modifier = modifier(MarkerTarget.ofField("plainField", "I", new MarkerFlags(Opcodes.ACC_FINAL | Opcodes.ACC_VOLATILE, 0)));
        byte[] original = readClassBytes(MarkerTargets.class);
        assertThrows(ModifyFormatException.class, () -> modifier.modify(original));
    }

    @Test
    void emptyModifierReturnsInputBytes() throws Exception {
        byte[] original = readClassBytes(MarkerTargets.class);
        assertSame(original, MarkerModifier.EMPTY.modify(original));
        assertTrue(MarkerModifier.EMPTY.isEmpty());
    }

    private static MarkerModifier modifier(MarkerTarget target) {
        return new MarkerModifier(Arrays.asList(target));
    }

    private static ClassNode readNode(byte[] classBytes) {
        ClassNode node = new ClassNode();
        new ClassReader(classBytes).accept(node, ClassReader.SKIP_FRAMES);
        return node;
    }

    private static FieldNode field(byte[] classBytes, String name) {
        for (FieldNode field : readNode(classBytes).fields) if (field.name.equals(name)) return field;
        throw new AssertionError("field not found: " + name);
    }

    private static MethodNode method(byte[] classBytes, String name) {
        for (MethodNode method : readNode(classBytes).methods) if (method.name.equals(name)) return method;
        throw new AssertionError("method not found: " + name);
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
