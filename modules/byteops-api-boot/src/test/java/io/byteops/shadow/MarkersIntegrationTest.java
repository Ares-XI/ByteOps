package io.byteops.shadow;

import fixtures.FinalFixture;
import fixtures.MarkerTargets;
import io.byteops.internal.format.ModifyClass;
import io.byteops.internal.format.data.ProvideField;
import io.byteops.internal.format.data.ProvideMethod;
import io.byteops.internal.format.functional.ExtendField;
import io.byteops.internal.format.functional.ExtendMethod;
import io.byteops.internal.format.functional.InterfaceImplementation;
import io.byteops.internal.format.functional.inject.Injector;
import io.byteops.internal.format.marker.MarkerFlags;
import io.byteops.internal.format.marker.MarkerModifier;
import io.byteops.internal.format.marker.MarkerTarget;
import io.byteops.internal.instrumentation.DataCacheRegistry;
import io.byteops.internal.instrumentation.JarClassLoader;
import io.byteops.internal.instrumentation.TestJarClassLoader;
import io.byteops.modify.Extend;
import io.byteops.modify.Modify;
import io.byteops.modify.Provide;
import io.byteops.modify.markers.add.Final;
import io.byteops.modify.markers.add.Synchronized;
import io.byteops.modify.markers.remove.NonFinal;
import io.byteops.modify.markers.remove.NonSynchronized;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * End-to-end check of the marker pipeline: markers change access flags of the target class, of the
 * members added by {@code @Extend} and of the members referenced by {@code @Provide}, and a marker
 * that cannot be applied rolls the whole {@code @Modify} class back.
 */
class MarkersIntegrationTest {
    private static Path modifyJar;
    private static TestJarClassLoader classLoader;

    @BeforeAll
    static void installModifyClassLoader() throws Exception {
        modifyJar = Files.createTempFile("byteops-marker-tests", ".jar");
        try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(modifyJar))) {
            addClass(out, ProvideMarkerMixin.class);
            addClass(out, ExtendMarkerMixin.class);
            addClass(out, ClassMarkerMixin.class);
        }

        classLoader = new TestJarClassLoader();
        classLoader.addJar(modifyJar.toFile());
        Field instance = JarClassLoader.class.getDeclaredField("instance");
        instance.setAccessible(true);
        instance.set(null, classLoader);
    }

    @Test
    void provideMembersLoseTheirFlags() throws Exception {
        MarkerFlags removeFinal = new MarkerFlags(0, Opcodes.ACC_FINAL);
        MarkerFlags removeSynchronized = new MarkerFlags(0, Opcodes.ACC_SYNCHRONIZED);
        MarkerModifier markers = new MarkerModifier(Arrays.asList(
                MarkerTarget.ofField("finalField", "I", removeFinal),
                MarkerTarget.ofMethod("synchronizedMethod", "()I", removeSynchronized)
        ));
        ModifyClass bundle = new ModifyClass(ProvideMarkerMixin.class, MarkerTargets.class,
                new ProvideField[]{new ProvideField(field(ProvideMarkerMixin.class, "finalField"), removeFinal)},
                new ExtendField[0],
                new ProvideMethod[]{new ProvideMethod(method(ProvideMarkerMixin.class, "synchronizedMethod"), removeSynchronized)},
                new ExtendMethod[0], new Injector[0], new InterfaceImplementation[0], markers);
        installRegistry(bundle);

        byte[] transformed = transform(MarkerTargets.class);

        assertNotNull(transformed);
        assertEquals(0, field(transformed, "finalField").access & Opcodes.ACC_FINAL);
        assertEquals(0, method(transformed, "synchronizedMethod").access & Opcodes.ACC_SYNCHRONIZED);

        Class<?> target = load(MarkerTargets.class, transformed);
        Object instance = target.getDeclaredConstructor().newInstance();
        assertEquals(0, target.getMethod("synchronizedMethod").invoke(instance));
    }

    @Test
    void extendMembersGainTheirFlags() throws Exception {
        MarkerFlags addFinal = new MarkerFlags(Opcodes.ACC_FINAL, 0);
        MarkerFlags addSynchronized = new MarkerFlags(Opcodes.ACC_SYNCHRONIZED, 0);

        ExtendField flagged = new ExtendField(field(ExtendMarkerMixin.class, "flagged"), MarkerTargets.class, addFinal);
        ExtendMethod hooked = new ExtendMethod(method(ExtendMarkerMixin.class, "hooked"), MarkerTargets.class,
                new ProvideField[0], new ProvideMethod[0], new ExtendField[0], new ExtendMethod[0], addSynchronized);
        hooked.updateMethodMap(new ExtendMethod[]{hooked});

        ModifyClass bundle = new ModifyClass(ExtendMarkerMixin.class, MarkerTargets.class,
                new ProvideField[0], new ExtendField[]{flagged}, new ProvideMethod[0],
                new ExtendMethod[]{hooked}, new Injector[0], new InterfaceImplementation[0], MarkerModifier.EMPTY);
        installRegistry(bundle);

        byte[] transformed = transform(MarkerTargets.class);

        assertNotNull(transformed);
        assertNotEquals(0, field(transformed, flagged.getTargetName()).access & Opcodes.ACC_FINAL);
        assertNotEquals(0, method(transformed, "hooked").access & Opcodes.ACC_SYNCHRONIZED);

        Class<?> target = load(MarkerTargets.class, transformed);
        Object instance = target.getDeclaredConstructor().newInstance();
        assertEquals(11, target.getMethod("hooked").invoke(instance));
    }

    @Test
    void classMarkerChangesTargetAccess() throws Exception {
        MarkerModifier markers = new MarkerModifier(Arrays.asList(MarkerTarget.ofClass(new MarkerFlags(0, Opcodes.ACC_FINAL))));
        ModifyClass bundle = new ModifyClass(ClassMarkerMixin.class, FinalFixture.class,
                new ProvideField[0], new ExtendField[0], new ProvideMethod[0],
                new ExtendMethod[0], new Injector[0], new InterfaceImplementation[0], markers);
        installRegistry(bundle);

        byte[] transformed = transform(FinalFixture.class);

        assertNotNull(transformed);
        assertEquals(0, read(transformed).access & Opcodes.ACC_FINAL);

        Class<?> target = load(FinalFixture.class, transformed);
        Object instance = target.getDeclaredConstructor().newInstance();
        assertEquals(1, target.getMethod("value").invoke(instance));
    }

    @Test
    void missingMarkerTargetRollsBackTheWholeBundle() throws Exception {
        ExtendField flagged = new ExtendField(field(ExtendMarkerMixin.class, "flagged"), MarkerTargets.class);
        MarkerModifier markers = new MarkerModifier(Arrays.asList(
                MarkerTarget.ofField("absent", "I", new MarkerFlags(0, Opcodes.ACC_FINAL))
        ));
        ModifyClass bundle = new ModifyClass(ExtendMarkerMixin.class, MarkerTargets.class,
                new ProvideField[0], new ExtendField[]{flagged}, new ProvideMethod[0],
                new ExtendMethod[0], new Injector[0], new InterfaceImplementation[0], markers);
        installRegistry(bundle);

        byte[] transformed = transform(MarkerTargets.class);

        assertNotNull(transformed);
        assertNull(findField(transformed, flagged.getTargetName()), "the bundle must be rolled back completely");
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

    private static byte[] transform(Class<?> type) throws Exception {
        return ShadowModifyTransformer.instance.transform(
                MarkersIntegrationTest.class.getClassLoader(),
                type.getName().replace('.', '/'),
                null,
                type.getProtectionDomain(),
                readClassBytes(type));
    }

    private static Class<?> load(Class<?> type, byte[] bytes) throws Exception {
        return new ChildLoader(type, bytes).loadClass(type.getName());
    }

    private static ClassNode read(byte[] classBytes) {
        ClassNode node = new ClassNode();
        new ClassReader(classBytes).accept(node, ClassReader.SKIP_FRAMES);
        return node;
    }

    private static FieldNode field(byte[] classBytes, String name) {
        FieldNode found = findField(classBytes, name);
        assertNotNull(found, "field not found: " + name);
        return found;
    }

    private static FieldNode findField(byte[] classBytes, String name) {
        for (FieldNode field : read(classBytes).fields) if (field.name.equals(name)) return field;
        return null;
    }

    private static MethodNode method(byte[] classBytes, String name) {
        for (MethodNode method : read(classBytes).methods) if (method.name.equals(name)) return method;
        throw new AssertionError("method not found: " + name);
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

    @Modify(MarkerTargets.class)
    public abstract static class ProvideMarkerMixin {
        @Provide @NonFinal private int finalField;

        @Provide @NonSynchronized
        public int synchronizedMethod() {
            return 0;
        }
    }

    @Modify(MarkerTargets.class)
    public abstract static class ExtendMarkerMixin {
        @Extend @Final private int flagged;

        @Extend @Synchronized
        public int hooked() {
            return 11;
        }
    }

    @Modify(FinalFixture.class)
    @NonFinal
    public abstract static class ClassMarkerMixin {
    }

    private static final class ChildLoader extends ClassLoader {
        private final Class<?> type;
        private final byte[] classBytes;

        ChildLoader(Class<?> type, byte[] classBytes) {
            super(MarkersIntegrationTest.class.getClassLoader());
            this.type = type;
            this.classBytes = classBytes;
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (!name.equals(type.getName())) return super.loadClass(name, resolve);
            synchronized (getClassLoadingLock(name)) {
                Class<?> loaded = findLoadedClass(name);
                if (loaded == null) loaded = defineClass(name, classBytes, 0, classBytes.length);
                if (resolve) resolveClass(loaded);
                return loaded;
            }
        }
    }
}
