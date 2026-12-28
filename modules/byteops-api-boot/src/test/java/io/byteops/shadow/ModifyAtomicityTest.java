package io.byteops.shadow;

import fixtures.AtomicityOther;
import fixtures.AtomicityTarget;
import fixtures.MarkerTargets;
import io.byteops.internal.asm.ClassInfo;
import io.byteops.internal.asm.TestClasses;
import io.byteops.internal.exceptions.ModifyFormatException;
import io.byteops.internal.format.ModifyClass;
import io.byteops.internal.format.data.ProvideField;
import io.byteops.internal.format.data.ProvideMethod;
import io.byteops.internal.format.functional.ExtendConstructor;
import io.byteops.internal.format.functional.ExtendField;
import io.byteops.internal.format.functional.ExtendMethod;
import io.byteops.internal.format.functional.InterfaceImplementation;
import io.byteops.internal.format.functional.inject.Injector;
import io.byteops.internal.format.marker.MarkerModifier;
import io.byteops.internal.instrumentation.DataCacheRegistry;
import io.byteops.internal.instrumentation.JarClassLoader;
import io.byteops.internal.instrumentation.TestJarClassLoader;
import io.byteops.modify.Extend;
import io.byteops.modify.Inject;
import io.byteops.modify.Modify;
import io.byteops.modify.util.At;
import io.byteops.modify.util.InjectResult;
import io.byteops.modify.util.MethodReference;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A {@code @Modify} class must be applied atomically: modifiers report failures instead of
 * silently returning the input bytes, and one failing bundle never leaves its own {@code @Extend}
 * members or injectors behind. Otherwise injections would reference members that were never added.
 */
class ModifyAtomicityTest {
    private static Path modifyJar;
    private static TestJarClassLoader classLoader;

    @BeforeAll
    static void installModifyClassLoader() throws Exception {
        modifyJar = Files.createTempFile("byteops-atomicity-tests", ".jar");
        try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(modifyJar))) {
            addClass(out, BundleAMixin.class);
            addClass(out, BundleBMixin.class);
            addClass(out, ConflictingFieldMixin.class);
        }

        classLoader = new TestJarClassLoader();
        classLoader.addJar(modifyJar.toFile());
        Field instance = JarClassLoader.class.getDeclaredField("instance");
        instance.setAccessible(true);
        instance.set(null, classLoader);
    }

    @AfterAll
    static void clearModifyClassLoader() throws Exception {
        Field instance = JarClassLoader.class.getDeclaredField("instance");
        instance.setAccessible(true);
        instance.set(null, null);
        if (classLoader != null) classLoader.close();
        if (modifyJar != null) Files.deleteIfExists(modifyJar);

        Field registry = DataCacheRegistry.class.getDeclaredField("instance");
        registry.setAccessible(true);
        registry.set(null, null);
    }

    @Test
    void failingBundleIsRolledBackWithoutPartialChanges() throws Exception {
        ExtendField first = new ExtendField(TestClasses.field(BundleAMixin.class, "first"), TestClasses.info(AtomicityTarget.class));
        ModifyClass valid = new ModifyClass(TestClasses.name(BundleAMixin.class), TestClasses.info(AtomicityTarget.class),
                new ProvideField[0], new ExtendField[]{first}, new ProvideMethod[0],
                new ExtendMethod[0], new ExtendConstructor[0], new Injector[0], new InterfaceImplementation[0], MarkerModifier.EMPTY);

        ExtendMethod hook = new ExtendMethod(TestClasses.method(BundleBMixin.class, "bundleBHook"), TestClasses.info(AtomicityTarget.class),
                new ProvideField[0], new ProvideMethod[0], new ExtendField[0], new ExtendMethod[0]);
        Injector injector = new Injector(TestClasses.method(BundleBMixin.class, "onValue"), TestClasses.info(AtomicityTarget.class),
                new ProvideField[0], new ExtendField[0], new ProvideMethod[0], new ExtendMethod[0]);
        ModifyClass broken = new ModifyClass(TestClasses.name(BundleBMixin.class), TestClasses.info(AtomicityTarget.class),
                new ProvideField[0], new ExtendField[0], new ProvideMethod[0],
                new ExtendMethod[]{hook}, new ExtendConstructor[0], new Injector[]{injector},
                new InterfaceImplementation[]{new InterfaceImplementation(TestClasses.info(AtomicityTarget.class), TestClasses.info(MissingMethods.class))},
                MarkerModifier.EMPTY);

        installRegistry(valid, broken);

        byte[] transformed = ShadowModifyTransformer.instance.transform(
                ModifyAtomicityTest.class.getClassLoader(),
                AtomicityTarget.class.getName().replace('.', '/'),
                null,
                AtomicityTarget.class.getProtectionDomain(),
                readClassBytes(AtomicityTarget.class));

        assertNotNull(transformed, "transformer must return class bytes");
        ClassNode node = read(transformed);
        assertTrue(hasField(node, first.getTargetName()), "valid bundle must stay applied");
        assertNull(findMethod(node, "bundleBHook"), "failed bundle's @Extend method must be rolled back");
        assertFalse(hasInjectorMethod(node), "failed bundle's injectors must not be applied");
        assertFalse(node.interfaces.contains(MissingMethods.class.getName().replace('.', '/')),
                "failed bundle's interface must not be added");

        Class<?> target = new ChildLoader(transformed).loadClass(AtomicityTarget.class.getName());
        Object instance = target.getDeclaredConstructor().newInstance();
        assertEquals(7, target.getMethod("value").invoke(instance));
    }

    @Test
    void extendFieldReportsForeignTargetInsteadOfSilentlySkipping() throws Exception {
        ExtendField first = new ExtendField(TestClasses.field(BundleAMixin.class, "first"), TestClasses.info(AtomicityTarget.class));
        assertThrows(ModifyFormatException.class, () -> first.modify(readClassBytes(AtomicityOther.class)));
    }

    @Test
    void extendFieldReportsNameThatAlreadyExistsInTarget() throws Exception {
        ExtendField conflicting = new ExtendField(TestClasses.field(ConflictingFieldMixin.class, "privateField"), TestClasses.info(MarkerTargets.class));
        assertThrows(ModifyFormatException.class, () -> conflicting.modify(readClassBytes(MarkerTargets.class)));
    }

    @Test
    void extendFieldIsIdempotentWhenAlreadyApplied() throws Exception {
        ExtendField first = new ExtendField(TestClasses.field(BundleAMixin.class, "first"), TestClasses.info(AtomicityTarget.class));
        byte[] once = first.modify(readClassBytes(AtomicityTarget.class));
        assertSame(once, first.modify(once));
    }

    @Test
    void extendMethodReportsDuplicateInsteadOfSilentlySkipping() throws Exception {
        ExtendMethod hook = new ExtendMethod(TestClasses.method(BundleBMixin.class, "bundleBHook"), TestClasses.info(AtomicityTarget.class),
                new ProvideField[0], new ProvideMethod[0], new ExtendField[0], new ExtendMethod[0]);
        hook.updateMethodMap(new ExtendMethod[]{hook});
        byte[] once = hook.modify(readClassBytes(AtomicityTarget.class));
        assertThrows(ModifyFormatException.class, () -> hook.modify(once));
    }

    @Test
    void interfaceImplementationReportsMissingMethods() throws Exception {
        InterfaceImplementation implementation = new InterfaceImplementation(TestClasses.info(AtomicityTarget.class), TestClasses.info(MissingMethods.class));
        assertThrows(ModifyFormatException.class, () -> implementation.modify(readClassBytes(AtomicityTarget.class)));
    }

    private static void installRegistry(ModifyClass... bundles) throws Exception {
        ShadowCacheRegistry.init();
        DataCacheRegistry registry = DataCacheRegistry.getInstance();
        assertNotNull(registry, "shadow cache registry must be installed");

        Field field = DataCacheRegistry.class.getDeclaredField("modifyClasses");
        field.setAccessible(true);
        @SuppressWarnings("unchecked")
        List<ModifyClass> cache = (List<ModifyClass>) field.get(registry);
        cache.clear();
        for (ModifyClass bundle : bundles) cache.add(bundle);
    }

    private static ClassNode read(byte[] classBytes) {
        ClassNode node = new ClassNode();
        new ClassReader(classBytes).accept(node, ClassReader.SKIP_FRAMES);
        return node;
    }

    private static boolean hasField(ClassNode node, String name) {
        for (FieldNode field : node.fields) if (field.name.equals(name)) return true;
        return false;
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

    private static void addClass(JarOutputStream out, Class<?> type) throws Exception {
        String path = type.getName().replace('.', '/') + ".class";
        try (InputStream input = type.getClassLoader().getResourceAsStream(path)) {
            assertNotNull(input, path);
            out.putNextEntry(new JarEntry(path));
            byte[] buffer = new byte[4096];
            int read;
            while ((read = input.read(buffer)) != -1) out.write(buffer, 0, read);
            out.closeEntry();
        }
    }

    public interface MissingMethods {
        int missing();
    }

    @Modify(AtomicityTarget.class)
    public abstract static class BundleAMixin {
        @Extend private int first;
    }

    @Modify(AtomicityTarget.class)
    public abstract static class BundleBMixin {
        @Extend public int bundleBHook() {
            return 1;
        }

        @Inject(at = At.HEAD, method = @MethodReference(method = "value", result = int.class))
        private InjectResult<Void> onValue() {
            return InjectResult.pass();
        }
    }

    @Modify(MarkerTargets.class)
    public abstract static class ConflictingFieldMixin {
        @Extend private int privateField;
    }

    private static final class ChildLoader extends ClassLoader {
        private final byte[] targetBytes;

        ChildLoader(byte[] targetBytes) {
            super(ModifyAtomicityTest.class.getClassLoader());
            this.targetBytes = targetBytes;
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (!name.equals(AtomicityTarget.class.getName())) return super.loadClass(name, resolve);
            synchronized (getClassLoadingLock(name)) {
                Class<?> loaded = findLoadedClass(name);
                if (loaded == null) loaded = defineClass(name, targetBytes, 0, targetBytes.length);
                if (resolve) resolveClass(loaded);
                return loaded;
            }
        }
    }
}
