package io.byteops.internal.format.functional;

import fixtures.ConstructorEnum;
import fixtures.ConstructorInterface;
import fixtures.ConstructorSuper;
import fixtures.ConstructorSuperTarget;
import fixtures.ConstructorTarget;
import io.byteops.internal.asm.ClassInfo;
import io.byteops.internal.asm.FieldInfo;
import io.byteops.internal.asm.MethodInfo;
import io.byteops.internal.asm.TestClasses;
import io.byteops.internal.exceptions.ModifyFormatException;
import io.byteops.internal.format.data.ProvideField;
import io.byteops.internal.format.data.ProvideMethod;
import io.byteops.internal.instrumentation.JarClassLoader;
import io.byteops.internal.instrumentation.TestJarClassLoader;
import io.byteops.modify.Constructor;
import io.byteops.modify.Extend;
import io.byteops.modify.Modify;
import io.byteops.modify.Provide;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@code @Constructor} adds a constructor of the {@code @Modify} class to the target: the body is
 * remapped like an {@code @Extend} method, the access modifier is preserved and {@code super(...)}
 * stays valid only when the modify class shares the superclass of the target.
 */
class ExtendConstructorTest {
    private static Path modifyJar;
    private static TestJarClassLoader classLoader;

    @BeforeAll
    static void installModifyClassLoader() throws Exception {
        modifyJar = Files.createTempFile("byteops-constructor-tests", ".jar");
        try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(modifyJar))) {
            addClass(out, ValueConstructorMixin.class);
            addClass(out, PrivateConstructorMixin.class);
            addClass(out, SuperConstructorMixin.class);
            addClass(out, DelegatingConstructorMixin.class);
            addClass(out, NonAnnotatedDelegationMixin.class);
            addClass(out, LambdaConstructorMixin.class);
            addClass(out, HelperConstructorMixin.class);
            addClass(out, FieldConstructorMixin.class);
            addClass(out, DuplicateConstructorMixin.class);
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
    }

    @Test
    void addsPublicConstructorWithProvidedFieldAccess() throws Exception {
        ProvideField value = new ProvideField(TestClasses.field(ValueConstructorMixin.class, "value"));
        ExtendConstructor extend = constructor(ValueConstructorMixin.class, int.class, ConstructorTarget.class, new ProvideField[]{value});

        byte[] transformed = extend.modify(readClassBytes(ConstructorTarget.class));

        MethodNode added = method(transformed, "<init>", "(I)V");
        assertEquals(Opcodes.ACC_PUBLIC, added.access & (Opcodes.ACC_PUBLIC | Opcodes.ACC_PROTECTED | Opcodes.ACC_PRIVATE));

        Class<?> target = new ChildLoader(ConstructorTarget.class, transformed).loadClass(ConstructorTarget.class.getName());
        Object instance = target.getDeclaredConstructor(int.class).newInstance(11);
        assertEquals(11, target.getMethod("value").invoke(instance));
    }

    @Test
    void keepsAccessModifierOfSourceConstructor() throws Exception {
        ExtendConstructor extend = constructor(PrivateConstructorMixin.class, int.class, ConstructorTarget.class, new ProvideField[0]);

        byte[] transformed = extend.modify(readClassBytes(ConstructorTarget.class));

        MethodNode added = method(transformed, "<init>", "(I)V");
        assertEquals(Opcodes.ACC_PRIVATE, added.access & (Opcodes.ACC_PUBLIC | Opcodes.ACC_PROTECTED | Opcodes.ACC_PRIVATE));
        assertThrows(NoSuchMethodException.class, () -> new ChildLoader(ConstructorTarget.class, transformed).loadClass(ConstructorTarget.class.getName()).getConstructor(int.class));
    }
    @Test
    void keepsSuperCallWhenSuperclassesMatch() throws Exception {
        ExtendConstructor extend = constructor(SuperConstructorMixin.class, int.class, ConstructorSuperTarget.class, new ProvideField[0]);

        byte[] transformed = extend.modify(readClassBytes(ConstructorSuperTarget.class));

        Class<?> target = new ChildLoader(ConstructorSuperTarget.class, transformed).loadClass(ConstructorSuperTarget.class.getName());
        Object instance = target.getDeclaredConstructor(int.class).newInstance(7);
        assertEquals(7, target.getMethod("value").invoke(instance));
    }

    @Test
    void rejectsSuperclassMismatch() throws Exception {
        ExtendConstructor extend = constructor(SuperConstructorMixin.class, int.class, ConstructorTarget.class, new ProvideField[0]);
        byte[] original = readClassBytes(ConstructorTarget.class);

        ModifyFormatException error = assertThrows(ModifyFormatException.class, () -> extend.modify(original));

        assertTrue(error.getMessage().contains("superclass"), error.getMessage());
    }

    @Test
    void delegatesThisCallToAnotherConstructor() throws Exception {
        ProvideField value = new ProvideField(TestClasses.field(DelegatingConstructorMixin.class, "value"));
        ExtendConstructor first = constructor(DelegatingConstructorMixin.class, int.class, ConstructorTarget.class, new ProvideField[]{value});
        ExtendConstructor second = constructor(DelegatingConstructorMixin.class, new Class<?>[]{int.class, int.class}, ConstructorTarget.class, new ProvideField[]{value});
        ExtendConstructor[] all = new ExtendConstructor[]{first, second};
        for (ExtendConstructor constructor : all) constructor.updateConstructorMap(all);

        byte[] transformed = first.modify(second.modify(readClassBytes(ConstructorTarget.class)));

        assertNotNull(method(transformed, "<init>", "(II)V"));
        Class<?> target = new ChildLoader(ConstructorTarget.class, transformed).loadClass(ConstructorTarget.class.getName());
        Object instance = target.getDeclaredConstructor(int.class).newInstance(3);
        assertEquals(7, target.getMethod("value").invoke(instance));
    }

    @Test
    void rejectsThisCallToNonAnnotatedConstructor() throws Exception {
        ExtendConstructor extend = constructor(NonAnnotatedDelegationMixin.class, int.class, ConstructorTarget.class, new ProvideField[0]);
        byte[] original = readClassBytes(ConstructorTarget.class);

        ModifyFormatException error = assertThrows(ModifyFormatException.class, () -> extend.modify(original));

        assertTrue(error.getMessage().contains("this(...) must delegate to another @Constructor"), error.getMessage());
    }

    @Test
    void supportsLambdaInConstructorBody() throws Exception {
        ProvideField value = new ProvideField(TestClasses.field(LambdaConstructorMixin.class, "value"));
        ExtendConstructor extend = constructor(LambdaConstructorMixin.class, int.class, ConstructorTarget.class, new ProvideField[]{value});

        byte[] transformed = extend.modify(readClassBytes(ConstructorTarget.class));

        Class<?> target = new ChildLoader(ConstructorTarget.class, transformed).loadClass(ConstructorTarget.class.getName());
        Object instance = target.getDeclaredConstructor(int.class).newInstance(4);
        assertEquals(5, target.getMethod("value").invoke(instance));
    }

    @Test
    void usesExtendMethodFromConstructor() throws Exception {
        ProvideField value = new ProvideField(TestClasses.field(HelperConstructorMixin.class, "value"));
        ExtendMethod doubled = new ExtendMethod(TestClasses.method(HelperConstructorMixin.class, "doubled", int.class), TestClasses.info(ConstructorTarget.class),
                new ProvideField[]{value}, new ProvideMethod[0], new ExtendField[0], new ExtendMethod[0]);
        doubled.updateMethodMap(new ExtendMethod[]{doubled});
        ExtendConstructor extend = new ExtendConstructor(TestClasses.constructor(HelperConstructorMixin.class, int.class), TestClasses.info(ConstructorTarget.class),
                new ProvideField[]{value}, new ProvideMethod[0], new ExtendField[0], new ExtendMethod[]{doubled});
        extend.updateConstructorMap(new ExtendConstructor[]{extend});

        byte[] transformed = extend.modify(doubled.modify(readClassBytes(ConstructorTarget.class)));

        Class<?> target = new ChildLoader(ConstructorTarget.class, transformed).loadClass(ConstructorTarget.class.getName());
        Object instance = target.getDeclaredConstructor(int.class).newInstance(5);
        assertEquals(10, target.getMethod("value").invoke(instance));
    }

    @Test
    void usesExtendFieldFromConstructor() throws Exception {
        ExtendField counter = new ExtendField(TestClasses.field(FieldConstructorMixin.class, "counter"), TestClasses.info(ConstructorTarget.class));
        ExtendMethod getter = new ExtendMethod(TestClasses.method(FieldConstructorMixin.class, "counter"), TestClasses.info(ConstructorTarget.class),
                new ProvideField[0], new ProvideMethod[0], new ExtendField[]{counter}, new ExtendMethod[0]);
        getter.updateMethodMap(new ExtendMethod[]{getter});
        ExtendConstructor extend = new ExtendConstructor(TestClasses.constructor(FieldConstructorMixin.class, int.class), TestClasses.info(ConstructorTarget.class),
                new ProvideField[0], new ProvideMethod[0], new ExtendField[]{counter}, new ExtendMethod[]{getter});
        extend.updateConstructorMap(new ExtendConstructor[]{extend});

        byte[] transformed = extend.modify(getter.modify(counter.modify(readClassBytes(ConstructorTarget.class))));

        Class<?> target = new ChildLoader(ConstructorTarget.class, transformed).loadClass(ConstructorTarget.class.getName());
        Object instance = target.getDeclaredConstructor(int.class).newInstance(9);
        assertEquals(9, target.getMethod("counter").invoke(instance));
    }

    @Test
    void rejectsExistingConstructorSignature() throws Exception {
        ExtendConstructor extend = constructor(DuplicateConstructorMixin.class, long.class, ConstructorTarget.class, new ProvideField[0]);
        byte[] original = readClassBytes(ConstructorTarget.class);

        ModifyFormatException error = assertThrows(ModifyFormatException.class, () -> extend.modify(original));

        assertTrue(error.getMessage().contains("constructor already exists"), error.getMessage());
    }

    @Test
    void rejectsInterfaceAndEnumTargets() throws Exception {
        MethodInfo source = TestClasses.constructor(ValueConstructorMixin.class, int.class);

        ExtendConstructor onInterface = new ExtendConstructor(source, TestClasses.info(ConstructorInterface.class), new ProvideField[0], new ProvideMethod[0], new ExtendField[0], new ExtendMethod[0]);
        assertThrows(ModifyFormatException.class, () -> onInterface.modify(readClassBytes(ConstructorInterface.class)));

        ExtendConstructor onEnum = new ExtendConstructor(source, TestClasses.info(ConstructorEnum.class), new ProvideField[0], new ProvideMethod[0], new ExtendField[0], new ExtendMethod[0]);
        assertThrows(ModifyFormatException.class, () -> onEnum.modify(readClassBytes(ConstructorEnum.class)));
    }

    private static ExtendConstructor constructor(Class<?> mixin, Class<?> parameter, Class<?> target, ProvideField[] provideFields) throws Exception {
        return constructor(mixin, new Class<?>[]{parameter}, target, provideFields);
    }

    private static ExtendConstructor constructor(Class<?> mixin, Class<?>[] parameters, Class<?> target, ProvideField[] provideFields) throws Exception {
        ExtendConstructor extend = new ExtendConstructor(TestClasses.constructor(mixin, parameters), TestClasses.info(target), provideFields, new ProvideMethod[0], new ExtendField[0], new ExtendMethod[0]);
        extend.updateConstructorMap(new ExtendConstructor[]{extend});
        return extend;
    }

    private static MethodNode method(byte[] classBytes, String name, String descriptor) {
        ClassNode node = new ClassNode();
        new ClassReader(classBytes).accept(node, ClassReader.SKIP_FRAMES);
        for (MethodNode method : node.methods) if (method.name.equals(name) && method.desc.equals(descriptor)) return method;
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

    @Modify(ConstructorTarget.class)
    public abstract static class ValueConstructorMixin {
        @Provide private int value;

        @Constructor
        public ValueConstructorMixin(int initial) {
            this.value = initial;
        }
    }

    @Modify(ConstructorTarget.class)
    public abstract static class PrivateConstructorMixin {
        @Constructor
        private PrivateConstructorMixin(int initial) {
        }
    }

    @Modify(ConstructorSuperTarget.class)
    public abstract static class SuperConstructorMixin extends ConstructorSuper {
        @Constructor
        public SuperConstructorMixin(int base) {
            super(base);
        }
    }

    @Modify(ConstructorTarget.class)
    public abstract static class DelegatingConstructorMixin {
        @Provide private int value;

        @Constructor
        public DelegatingConstructorMixin(int initial) {
            this(initial, initial + 1);
        }

        @Constructor
        public DelegatingConstructorMixin(int initial, int extra) {
            this.value = initial + extra;
        }
    }

    @Modify(ConstructorTarget.class)
    public abstract static class NonAnnotatedDelegationMixin {
        @Constructor
        public NonAnnotatedDelegationMixin(int initial) {
            this();
        }

        private NonAnnotatedDelegationMixin() {
        }
    }

    @Modify(ConstructorTarget.class)
    public abstract static class LambdaConstructorMixin {
        @Provide private int value;

        @Constructor
        public LambdaConstructorMixin(int initial) {
            java.util.function.IntUnaryOperator operator = x -> x + 1;
            this.value = operator.applyAsInt(initial);
        }
    }

    @Modify(ConstructorTarget.class)
    public abstract static class HelperConstructorMixin {
        @Provide private int value;

        @Extend
        public int doubled(int input) {
            return input * 2;
        }

        @Constructor
        public HelperConstructorMixin(int initial) {
            this.value = doubled(initial);
        }
    }

    @Modify(ConstructorTarget.class)
    public abstract static class FieldConstructorMixin {
        @Extend private int counter;

        @Extend
        public int counter() {
            return counter;
        }

        @Constructor
        public FieldConstructorMixin(int initial) {
            this.counter = initial;
        }
    }

    @Modify(ConstructorTarget.class)
    public abstract static class DuplicateConstructorMixin {
        @Constructor
        public DuplicateConstructorMixin(long value) {
        }
    }

    private static final class ChildLoader extends ClassLoader {
        private final Class<?> type;
        private final byte[] classBytes;

        ChildLoader(Class<?> type, byte[] classBytes) {
            super(ExtendConstructorTest.class.getClassLoader());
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
