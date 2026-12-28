package io.byteops.shadow;

import fixtures.ConstructorTarget;
import fixtures.FinalFixture;
import fixtures.MarkerTargets;
import io.byteops.internal.asm.FieldInfo;
import io.byteops.internal.asm.MethodInfo;
import io.byteops.internal.asm.TestClasses;
import io.byteops.internal.format.ModifyClass;
import io.byteops.internal.format.data.ProvideField;
import io.byteops.internal.format.data.ProvideMethod;
import io.byteops.internal.format.functional.ExtendConstructor;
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
import io.byteops.modify.Mutable;
import io.byteops.modify.Provide;
import io.byteops.modify.Visible;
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
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * End-to-end check of the marker pipeline: {@code @Visible} and {@code @Mutable} change the access
 * flags of the target class, of the members added by {@code @Extend} and of the members referenced
 * by {@code @Provide}; a marker that cannot be applied rolls the whole {@code @Modify} class back.
 */
class MarkersIntegrationTest {
    private static final MarkerFlags MUTABLE = new MarkerFlags(0, Opcodes.ACC_FINAL);
    private static final MarkerFlags VISIBLE = new MarkerFlags(Opcodes.ACC_PUBLIC, Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED);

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
    void provideMembersGetMarkers() throws Exception {
        MarkerModifier markers = new MarkerModifier(Arrays.asList(
                MarkerTarget.ofField("finalField", "I", MUTABLE),
                MarkerTarget.ofField("privateField", "I", VISIBLE),
                MarkerTarget.ofField("protectedField", "I", VISIBLE),
                MarkerTarget.ofMethod("privateMethod", "()I", VISIBLE)
        ));
        ModifyClass bundle = new ModifyClass(TestClasses.name(ProvideMarkerMixin.class), TestClasses.info(MarkerTargets.class),
                new ProvideField[]{
                        new ProvideField(field(ProvideMarkerMixin.class, "finalField"), MUTABLE),
                        new ProvideField(field(ProvideMarkerMixin.class, "privateField"), VISIBLE),
                        new ProvideField(field(ProvideMarkerMixin.class, "protectedField"), VISIBLE)
                },
                new ExtendField[0],
                new ProvideMethod[]{new ProvideMethod(method(ProvideMarkerMixin.class, "privateMethod"), VISIBLE)},
                new ExtendMethod[0], new ExtendConstructor[0], new Injector[0], new InterfaceImplementation[0], markers);
        installRegistry(bundle);

        byte[] transformed = transform(MarkerTargets.class);

        assertNotNull(transformed);
        assertEquals(0, field(transformed, "finalField").access & Opcodes.ACC_FINAL);
        assertNotEquals(0, field(transformed, "privateField").access & Opcodes.ACC_PUBLIC);
        assertEquals(0, field(transformed, "privateField").access & Opcodes.ACC_PRIVATE);
        assertNotEquals(0, field(transformed, "protectedField").access & Opcodes.ACC_PUBLIC);
        assertEquals(0, field(transformed, "protectedField").access & Opcodes.ACC_PROTECTED);
        assertNotEquals(0, method(transformed, "privateMethod").access & Opcodes.ACC_PUBLIC);
        assertEquals(0, method(transformed, "privateMethod").access & Opcodes.ACC_PRIVATE);

        Class<?> target = load(MarkerTargets.class, transformed);
        assertFalse(Modifier.isFinal(target.getDeclaredField("finalField").getModifiers()));
        assertTrue(Modifier.isPublic(target.getDeclaredField("privateField").getModifiers()));
        assertTrue(Modifier.isPublic(target.getDeclaredField("protectedField").getModifiers()));
        assertTrue(Modifier.isPublic(target.getDeclaredMethod("privateMethod").getModifiers()));
        assertEquals(42, target.getMethod("plainMethod").invoke(target.getDeclaredConstructor().newInstance()));
    }

    @Test
    void extendMembersGetMarkers() throws Exception {
        ExtendField flagged = new ExtendField(field(ExtendMarkerMixin.class, "flagged"), TestClasses.info(MarkerTargets.class), VISIBLE);
        ExtendMethod hooked = new ExtendMethod(method(ExtendMarkerMixin.class, "hooked"), TestClasses.info(MarkerTargets.class),
                new ProvideField[0], new ProvideMethod[0], new ExtendField[0], new ExtendMethod[0], MUTABLE);
        hooked.updateMethodMap(new ExtendMethod[]{hooked});

        ModifyClass bundle = new ModifyClass(TestClasses.name(ExtendMarkerMixin.class), TestClasses.info(MarkerTargets.class),
                new ProvideField[0], new ExtendField[]{flagged}, new ProvideMethod[0],
                new ExtendMethod[]{hooked}, new ExtendConstructor[0], new Injector[0], new InterfaceImplementation[0], MarkerModifier.EMPTY);
        installRegistry(bundle);

        byte[] transformed = transform(MarkerTargets.class);

        assertNotNull(transformed);
        FieldNode added = field(transformed, flagged.getTargetName());
        assertNotEquals(0, added.access & Opcodes.ACC_PUBLIC);
        assertEquals(0, added.access & Opcodes.ACC_PRIVATE);
        MethodNode hook = method(transformed, "hooked");
        assertEquals(0, hook.access & Opcodes.ACC_FINAL);
        assertNotEquals(0, hook.access & Opcodes.ACC_PUBLIC);

        Class<?> target = load(MarkerTargets.class, transformed);
        assertEquals(11, target.getMethod("hooked").invoke(target.getDeclaredConstructor().newInstance()));
    }

    @Test
    void classMarkerMakesNestedTargetPublic() throws Exception {
        Class<?> hidden = Class.forName("fixtures.PrivateNestedFixture$Hidden");
        MarkerModifier markers = new MarkerModifier(Arrays.asList(MarkerTarget.ofClass(VISIBLE)));
        ModifyClass bundle = new ModifyClass(TestClasses.name(ClassMarkerMixin.class), TestClasses.info(hidden),
                new ProvideField[0], new ExtendField[0], new ProvideMethod[0],
                new ExtendMethod[0], new ExtendConstructor[0], new Injector[0], new InterfaceImplementation[0], markers);
        installRegistry(bundle);

        byte[] transformed = transform(hidden);

        assertNotNull(transformed);
        assertNotEquals(0, read(transformed).access & Opcodes.ACC_PUBLIC);

        Class<?> target = load(hidden, transformed);
        assertTrue(Modifier.isPublic(target.getModifiers()), "nested class must be public at runtime");
    }

    @Test
    void classMarkerRemovesFinalFromTarget() throws Exception {
        MarkerModifier markers = new MarkerModifier(Arrays.asList(MarkerTarget.ofClass(MUTABLE)));
        ModifyClass bundle = new ModifyClass(TestClasses.name(ClassMarkerMixin.class), TestClasses.info(FinalFixture.class),
                new ProvideField[0], new ExtendField[0], new ProvideMethod[0],
                new ExtendMethod[0], new ExtendConstructor[0], new Injector[0], new InterfaceImplementation[0], markers);
        installRegistry(bundle);

        byte[] transformed = transform(FinalFixture.class);

        assertNotNull(transformed);
        assertEquals(0, read(transformed).access & Opcodes.ACC_FINAL);

        Class<?> target = load(FinalFixture.class, transformed);
        assertFalse(Modifier.isFinal(target.getModifiers()));
        assertEquals(1, target.getMethod("value").invoke(target.getDeclaredConstructor().newInstance()));
    }

    @Test
    void constructorMarkerMakesPrivateConstructorPublic() throws Exception {
        MarkerModifier markers = new MarkerModifier(Arrays.asList(MarkerTarget.ofMethod("<init>", "()V", VISIBLE)));
        ModifyClass bundle = new ModifyClass(TestClasses.name(ClassMarkerMixin.class), TestClasses.info(ConstructorTarget.class),
                new ProvideField[0], new ExtendField[0], new ProvideMethod[0],
                new ExtendMethod[0], new ExtendConstructor[0], new Injector[0], new InterfaceImplementation[0], markers);
        installRegistry(bundle);

        byte[] transformed = transform(ConstructorTarget.class);

        assertNotNull(transformed);
        assertNotEquals(0, method(transformed, "<init>", "()V").access & Opcodes.ACC_PUBLIC);

        Class<?> target = load(ConstructorTarget.class, transformed);
        assertTrue(Modifier.isPublic(target.getDeclaredConstructor().getModifiers()), "private constructor must be public at runtime");
        assertEquals(1, target.getMethod("value").invoke(target.getDeclaredConstructor().newInstance()));
    }

    @Test
    void missingMarkerTargetRollsBackTheWholeBundle() throws Exception {
        ExtendField flagged = new ExtendField(field(ExtendMarkerMixin.class, "flagged"), TestClasses.info(MarkerTargets.class));
        MarkerModifier markers = new MarkerModifier(Arrays.asList(MarkerTarget.ofField("absent", "I", MUTABLE)));
        ModifyClass bundle = new ModifyClass(TestClasses.name(ExtendMarkerMixin.class), TestClasses.info(MarkerTargets.class),
                new ProvideField[0], new ExtendField[]{flagged}, new ProvideMethod[0],
                new ExtendMethod[0], new ExtendConstructor[0], new Injector[0], new InterfaceImplementation[0], markers);
        installRegistry(bundle);

        byte[] transformed = transform(MarkerTargets.class);

        assertNotNull(transformed);
        assertNull(findField(transformed, flagged.getTargetName()), "the bundle must be rolled back completely");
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

    private static MethodNode method(byte[] classBytes, String name, String descriptor) {
        for (MethodNode method : read(classBytes).methods) if (method.name.equals(name) && method.desc.equals(descriptor)) return method;
        throw new AssertionError("method not found: " + name + descriptor);
    }

    private static FieldInfo field(Class<?> type, String name) {
        return TestClasses.field(type, name);
    }

    private static MethodInfo method(Class<?> type, String name) {
        return TestClasses.method(type, name);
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
        @Provide @Mutable private final int finalField = 0;

        @Provide @Visible private int privateField;

        @Provide @Visible protected int protectedField;

        @Provide @Visible
        private int privateMethod() {
            return 0;
        }
    }

    @Modify(MarkerTargets.class)
    public abstract static class ExtendMarkerMixin {
        @Extend @Visible private int flagged;

        @Extend @Mutable
        public final int hooked() {
            return 11;
        }
    }

    @Modify(FinalFixture.class)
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

