package io.byteops.premainapi;

import fixtures.AtomicityTarget;
import fixtures.MarkerTargets;
import io.byteops.internal.exceptions.ModifyFormatException;
import io.byteops.internal.format.ModifyClass;
import io.byteops.modify.Extend;
import io.byteops.modify.Inject;
import io.byteops.modify.Modify;
import io.byteops.modify.util.At;
import io.byteops.modify.util.InjectResult;
import io.byteops.modify.util.MethodReference;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AsmClassModifyTest {
    @Test
    void appliesExtendMembersAndInjectors() throws Exception {
        ModifyClass modifications = AsmClassParser.parse(readClassBytes(MarkerMixin.class));
        byte[] modified = AsmClassModify.modify(readClassBytes(MarkerTargets.class), modifications);

        ClassNode node = read(modified);
        assertNotNull(findFieldStartingWith(node, "added$"), "the @Extend field is added under a unique name");
        assertNotNull(findMethod(node, "extended"), "the @Extend method is added");
        assertTrue(hasInjectorMethod(node), "the @Inject method is added");

        Class<?> target = new ChildLoader(modified).loadClass(MarkerTargets.class.getName());
        Object instance = target.getDeclaredConstructor().newInstance();
        assertEquals(99, target.getMethod("plainMethod").invoke(instance), "the @Inject at HEAD stops the original method");
        assertEquals(7, target.getMethod("extended").invoke(instance));
    }

    @Test
    void rejectsForeignTargetClass() throws Exception {
        ModifyClass modifications = AsmClassParser.parse(readClassBytes(MarkerMixin.class));
        byte[] foreign = readClassBytes(AtomicityTarget.class);

        ModifyFormatException error = assertThrows(ModifyFormatException.class, () -> AsmClassModify.modify(foreign, modifications));
        assertTrue(error.getMessage().contains("target class mismatch"), error.getMessage());
    }

    @Test
    void skipsMissingInput() throws Exception {
        byte[] targetBytes = readClassBytes(MarkerTargets.class);
        assertSame(targetBytes, AsmClassModify.modify(targetBytes, null));

        ModifyClass modifications = AsmClassParser.parse(readClassBytes(MarkerMixin.class));
        byte[] empty = new byte[0];
        assertSame(empty, AsmClassModify.modify(empty, modifications));
        assertNull(AsmClassModify.modify(null, modifications));
    }

    private static ClassNode read(byte[] classBytes) {
        ClassNode node = new ClassNode();
        new ClassReader(classBytes).accept(node, ClassReader.SKIP_FRAMES);
        return node;
    }

    private static FieldNode findFieldStartingWith(ClassNode node, String prefix) {
        for (FieldNode field : node.fields) if (field.name.startsWith(prefix)) return field;
        return null;
    }

    private static MethodNode findMethod(ClassNode node, String name) {
        for (MethodNode method : node.methods) if (method.name.equals(name)) return method;
        return null;
    }

    private static boolean hasInjectorMethod(ClassNode node) {
        for (MethodNode method : node.methods) if (method.name.startsWith("injector$")) return true;
        return false;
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

    @Modify(MarkerTargets.class)
    public abstract static class MarkerMixin extends MarkerTargets {
        @Extend
        private int added;

        @Extend
        public int extended() {
            return 7;
        }

        @Inject(at = At.HEAD, method = @MethodReference(method = "plainMethod", result = int.class))
        private InjectResult<Integer> head() {
            return InjectResult.stop(99);
        }
    }

    private static final class ChildLoader extends ClassLoader {
        private final byte[] targetBytes;

        ChildLoader(byte[] targetBytes) {
            super(AsmClassModifyTest.class.getClassLoader());
            this.targetBytes = targetBytes;
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (!name.equals(MarkerTargets.class.getName())) return super.loadClass(name, resolve);
            synchronized (getClassLoadingLock(name)) {
                Class<?> loaded = findLoadedClass(name);
                if (loaded == null) loaded = defineClass(name, targetBytes, 0, targetBytes.length);
                if (resolve) resolveClass(loaded);
                return loaded;
            }
        }
    }
}
