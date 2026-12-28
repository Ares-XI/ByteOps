package io.byteops.internal.format.functional.inject;

import io.byteops.internal.asm.ClassInfo;
import io.byteops.internal.asm.MethodInfo;
import io.byteops.internal.asm.TestClasses;
import io.byteops.internal.exceptions.ModifyFormatException;
import io.byteops.internal.format.ModifyAnnotations;
import io.byteops.internal.format.data.ProvideField;
import io.byteops.internal.format.data.ProvideMethod;
import io.byteops.internal.format.functional.ExtendField;
import io.byteops.internal.format.functional.ExtendMethod;
import io.byteops.internal.format.functional.InterfaceImplementation;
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

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InjectionEngineTest {
    private static Path modifyJar;
    private static TestJarClassLoader classLoader;

    @BeforeAll
    static void installModifyClassLoader() throws Exception {
        modifyJar = Files.createTempFile("byteops-inject-tests", ".jar");
        try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(modifyJar))) {
            addClass(out, Mixin.class);
            addClass(out, BadMixin.class);
            addClass(out, ConstructorMixin.class);
            addClass(out, ConstructorArgMixin.class);
            addClass(out, StaticMixin.class);
            addClass(out, WidenMixin.class);
            addClass(out, SignatureMixin.class);
            addClass(out, HeadLocalMixin.class);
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
    void appliesAllInjectionPointTypesAndHonorsPriority() throws Exception {
        ExtendField trace = new ExtendField(TestClasses.field(Mixin.class, "trace"), TestClasses.info(Target.class));
        byte[] targetBytes = trace.modify(readClassBytes(Target.class));
        List<Injector> injectors = injectorsOf(Mixin.class, TestClasses.info(Target.class), trace);
        byte[] transformed = InjectionEngine.apply(targetBytes, injectors, Target.class.getClassLoader());

        Class<?> target = new ChildLoader(transformed).loadClass(Target.class.getName());
        Object instance = target.getDeclaredConstructor().newInstance();

        assertEquals(101, target.getMethod("arithmetic", int.class, int.class).invoke(instance, 3, 4));
        assertEquals(3, target.getMethod("jump", int.class).invoke(instance, 3));
        assertEquals(8, target.getMethod("invoked", int.class).invoke(instance, 2));
        assertEquals(4, target.getMethod("returns", int.class).invoke(instance, 4));
        assertEquals(5, target.getMethod("readField").invoke(instance));
        target.getMethod("write", int.class).invoke(instance, 7);
        target.getMethod("write", int.class).invoke(instance, 5);
        assertEquals(1, target.getMethod("create").invoke(instance));
        assertThrows(InvocationTargetException.class, () -> target.getMethod("fail").invoke(instance));
    }

    @Test
    void sameInjectorListCanBeAppliedTwice() throws Exception {
        ExtendField trace = new ExtendField(TestClasses.field(Mixin.class, "trace"), TestClasses.info(Target.class));
        byte[] targetBytes = trace.modify(readClassBytes(Target.class));
        List<Injector> injectors = injectorsOf(Mixin.class, TestClasses.info(Target.class), trace);

        byte[] first = InjectionEngine.apply(targetBytes, injectors, Target.class.getClassLoader());
        byte[] second = InjectionEngine.apply(targetBytes, injectors, Target.class.getClassLoader());

        Object firstTarget = new ChildLoader(first).loadClass(Target.class.getName()).getDeclaredConstructor().newInstance();
        Object secondTarget = new ChildLoader(second).loadClass(Target.class.getName()).getDeclaredConstructor().newInstance();
        assertEquals(101, firstTarget.getClass().getMethod("arithmetic", int.class, int.class).invoke(firstTarget, 3, 4));
        assertEquals(101, secondTarget.getClass().getMethod("arithmetic", int.class, int.class).invoke(secondTarget, 3, 4));
    }

    @Test
    void failedInjectorIsSkippedWithoutThrowing() throws Exception {
        byte[] original = readClassBytes(Target.class);
        MethodInfo badMethod = TestClasses.method(BadMixin.class, "bad");
        Injector injector = new Injector(badMethod, TestClasses.info(Target.class),
                new ProvideField[0], new ExtendField[0], new ProvideMethod[0],
                new ExtendMethod[0]);

        List<Injector> injectors = new ArrayList<>();
        injectors.add(injector);
        byte[] result = InjectionEngine.apply(original, injectors, Target.class.getClassLoader());
        assertArrayEquals(original, result);
    }

    @Test
    void extendFieldIsIdempotent() throws Exception {
        ExtendField trace = new ExtendField(TestClasses.field(Mixin.class, "trace"), TestClasses.info(Target.class));
        byte[] once = trace.modify(readClassBytes(Target.class));
        byte[] twice = trace.modify(once);
        assertSame(once, twice);
    }

    @Test
    void extendMethodIsAddedToTarget() throws Exception {
        ExtendField trace = new ExtendField(TestClasses.field(Mixin.class, "trace"), TestClasses.info(Target.class));
        byte[] targetBytes = trace.modify(readClassBytes(Target.class));

        MethodInfo method = TestClasses.method(Mixin.class, "extended", int.class);
        ExtendMethod extended = new ExtendMethod(method, TestClasses.info(Target.class),
                new ProvideField[0], new ProvideMethod[0], new ExtendField[]{trace}, new ExtendMethod[0]);
        extended.updateMethodMap(new ExtendMethod[]{extended});
        byte[] transformed = extended.modify(targetBytes);

        Class<?> target = new ChildLoader(transformed).loadClass(Target.class.getName());
        Object instance = target.getDeclaredConstructor().newInstance();
        assertEquals(5, target.getMethod("extended", int.class).invoke(instance, 4));
    }

    @Test
    void interfaceIsAddedOnlyWhenImplemented() throws Exception {
        byte[] targetBytes = readClassBytes(Target.class);
        InterfaceImplementation implementation = new InterfaceImplementation(TestClasses.info(Target.class), TestClasses.info(Runnable.class));
        byte[] transformed = implementation.modify(targetBytes);

        ClassNode node = new ClassNode();
        new ClassReader(transformed).accept(node, ClassReader.SKIP_FRAMES);
        assertTrue(node.interfaces.contains("java/lang/Runnable"));

        Class<?> target = new ChildLoader(transformed).loadClass(Target.class.getName());
        assertTrue(Runnable.class.isAssignableFrom(target));
    }

    @Test
    void missingInterfaceImplementationIsRejected() throws Exception {
        InterfaceImplementation implementation = new InterfaceImplementation(TestClasses.info(Target.class), TestClasses.info(MissingInterface.class));
        byte[] original = readClassBytes(Target.class);
        assertThrows(ModifyFormatException.class, () -> implementation.modify(original));
    }

    @Test
    void constructorHeadInjectionWorksWithoutArguments() throws Exception {
        ExtendField hits = new ExtendField(TestClasses.field(ConstructorMixin.class, "constructorHits"), TestClasses.info(Target.class));
        byte[] targetBytes = hits.modify(readClassBytes(Target.class));
        List<Injector> injectors = injectorsOf(ConstructorMixin.class, TestClasses.info(Target.class), hits);
        byte[] transformed = InjectionEngine.apply(targetBytes, injectors, Target.class.getClassLoader());

        Class<?> target = new ChildLoader(transformed).loadClass(Target.class.getName());
        Object instance = target.getDeclaredConstructor(
                double.class, double.class, double.class,
                double.class, double.class, double.class)
                .newInstance(1d, 2d, 3d, 4d, 5d, 6d);

        assertEquals(1, generatedInt(target, instance, "constructorHits"));
    }

    @Test
    void constructorHeadInjectionReceivesArg() throws Exception {
        ExtendField seen = new ExtendField(TestClasses.field(ConstructorArgMixin.class, "minXSeen"), TestClasses.info(Target.class));
        byte[] targetBytes = seen.modify(readClassBytes(Target.class));
        List<Injector> injectors = injectorsOf(ConstructorArgMixin.class, TestClasses.info(Target.class), seen);
        byte[] transformed = InjectionEngine.apply(targetBytes, injectors, Target.class.getClassLoader());

        Class<?> target = new ChildLoader(transformed).loadClass(Target.class.getName());
        Object instance = target.getDeclaredConstructor(
                double.class, double.class, double.class,
                double.class, double.class, double.class)
                .newInstance(3.25d, 2d, 3d, 4d, 5d, 6d);

        assertEquals(3.25d, generatedDouble(target, instance, "minXSeen"), 0.0d);
    }

    @Test
    void staticFloorInjectionWorks() throws Exception {
        ExtendField hits = new ExtendField(TestClasses.field(StaticMixin.class, "floorHits"), TestClasses.info(Target.class));
        byte[] targetBytes = hits.modify(readClassBytes(Target.class));
        List<Injector> injectors = injectorsOf(StaticMixin.class, TestClasses.info(Target.class), hits);
        byte[] transformed = InjectionEngine.apply(targetBytes, injectors, Target.class.getClassLoader());

        Class<?> target = new ChildLoader(transformed).loadClass(Target.class.getName());
        Method floor = target.getMethod("floor", double.class);
        assertEquals(3, ((Number) floor.invoke(null, 3.7d)).intValue());
        floor.invoke(null, 4.2d);
        assertEquals(2, generatedInt(target, null, "floorHits"));
    }

    @Test
    void injectorKeepsItsAnchorWhenEarlierInjectorInsertsCode() throws Exception {
        ExtendField laddHits = new ExtendField(TestClasses.field(WidenMixin.class, "laddHits"), TestClasses.info(Target.class));
        ExtendField conversionHits = new ExtendField(TestClasses.field(WidenMixin.class, "conversionHits"), TestClasses.info(Target.class));
        byte[] targetBytes = laddHits.modify(readClassBytes(Target.class));
        targetBytes = conversionHits.modify(targetBytes);
        List<Injector> injectors = new ArrayList<>();
        injectors.add(injectorOf(TestClasses.method(WidenMixin.class, "onAdd"), laddHits, conversionHits));
        injectors.add(injectorOf(TestClasses.method(WidenMixin.class, "onConversion"), laddHits, conversionHits));
        byte[] transformed = InjectionEngine.apply(targetBytes, injectors, Target.class.getClassLoader());

        Class<?> target = new ChildLoader(transformed).loadClass(Target.class.getName());
        Object instance = target.getDeclaredConstructor().newInstance();

        assertEquals(4, target.getMethod("widen", int.class, long.class).invoke(instance, 1, 3L));
        assertEquals(1, generatedInt(target, instance, "laddHits"));
        assertEquals(1, generatedInt(target, instance, "conversionHits"));
    }

    @Test
    void argAndLocalArePassedInDescriptorOrder() throws Exception {
        ExtendField mixedSum = new ExtendField(TestClasses.field(SignatureMixin.class, "mixedSum"), TestClasses.info(Target.class));
        byte[] targetBytes = mixedSum.modify(readClassBytes(Target.class));
        List<Injector> injectors = new ArrayList<>();
        injectors.add(injectorOf(TestClasses.method(SignatureMixin.class, "ordered", int.class, int.class, long.class), mixedSum));
        byte[] transformed = InjectionEngine.apply(targetBytes, injectors, Target.class.getClassLoader());

        Class<?> target = new ChildLoader(transformed).loadClass(Target.class.getName());
        Object instance = target.getDeclaredConstructor().newInstance();

        assertEquals(10, target.getMethod("combine", int.class, long.class).invoke(instance, 2, 3L));
        assertEquals(5023, generatedInt(target, instance, "mixedSum"));
    }

    @Test
    void injectorParameterWithoutAnnotationIsRejected() throws Exception {
        assertRejected(TestClasses.method(SignatureMixin.class, "unannotated", int.class, int.class));
    }

    @Test
    void argTypeMismatchIsRejected() throws Exception {
        assertRejected(TestClasses.method(SignatureMixin.class, "argTypeMismatch", long.class));
    }

    @Test
    void argOutOfBoundsIsRejected() throws Exception {
        assertRejected(TestClasses.method(SignatureMixin.class, "argOutOfBounds", int.class));
    }

    @Test
    void localTypeMismatchIsRejected() throws Exception {
        assertRejected(TestClasses.method(SignatureMixin.class, "localTypeMismatch", long.class));
    }

    @Test
    void localOutOfBoundsIsRejected() throws Exception {
        assertRejected(TestClasses.method(SignatureMixin.class, "localOutOfBounds", int.class));
    }

    @Test
    void localBeforeAssignmentIsRejected() throws Exception {
        assertRejected(TestClasses.method(HeadLocalMixin.class, "onHead", int.class));
    }

    @Test
    void localWithoutDebugInfoIsRejected() throws Exception {
        byte[] original = stripLocalVariables(readClassBytes(Target.class));
        List<Injector> injectors = new ArrayList<>();
        injectors.add(injectorOf(TestClasses.method(SignatureMixin.class, "ordered", int.class, int.class, long.class)));
        byte[] result = InjectionEngine.apply(original, injectors, Target.class.getClassLoader());
        assertArrayEquals(original, result);
    }

    private static void assertRejected(MethodInfo method) throws Exception {
        byte[] original = readClassBytes(Target.class);
        List<Injector> injectors = new ArrayList<>();
        injectors.add(injectorOf(method));
        byte[] result = InjectionEngine.apply(original, injectors, Target.class.getClassLoader());
        assertArrayEquals(original, result);
    }

    private static byte[] stripLocalVariables(byte[] classBytes) {
        ClassNode node = new ClassNode();
        new ClassReader(classBytes).accept(node, 0);
        for (org.objectweb.asm.tree.MethodNode method : node.methods) method.localVariables = null;
        org.objectweb.asm.ClassWriter writer = new org.objectweb.asm.ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    private static Injector injectorOf(MethodInfo method, ExtendField... extendFields) {
        return new Injector(method, TestClasses.info(Target.class),
                new ProvideField[0], extendFields, new ProvideMethod[0],
                new ExtendMethod[0]);
    }
    private static int generatedInt(Class<?> target, Object instance, String prefix) throws Exception {
        Field field = generatedField(target, prefix);
        return ((Number) field.get(instance)).intValue();
    }

    private static double generatedDouble(Class<?> target, Object instance, String prefix) throws Exception {
        Field field = generatedField(target, prefix);
        return ((Number) field.get(instance)).doubleValue();
    }

    private static Field generatedField(Class<?> target, String prefix) throws Exception {
        for (Field field : target.getDeclaredFields()) {
            if (field.getName().startsWith(prefix + "$")) {
                field.setAccessible(true);
                return field;
            }
        }
        throw new AssertionError("generated field not found: " + prefix);
    }

    private static List<Injector> injectorsOf(Class<?> mixin, ClassInfo target, ExtendField... extendFields) throws Exception {
        List<Injector> injectors = new ArrayList<>();
        for (MethodInfo method : TestClasses.info(mixin).methods()) {
            if (!method.hasAnnotation(ModifyAnnotations.INJECT)) continue;
            injectors.add(new Injector(method, target,
                    new ProvideField[0], extendFields, new ProvideMethod[0],
                    new ExtendMethod[0]));
        }
        return injectors;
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

    @Modify(Target.class)
    public abstract static class Mixin {
        @Extend private int trace;

        @Inject(at = At.HEAD, method = @MethodReference(method = "<init>"))
        private InjectResult<Void> onInit() {
            trace++;
            return InjectResult.pass();
        }

        @Inject(at = At.BINARY, priority = 10, method = @MethodReference(method = "arithmetic", parameters = {int.class, int.class}, result = int.class))
        private InjectResult<Integer> highBinary() {
            return InjectResult.stop(trace + 100);
        }

        @Inject(at = At.BINARY, priority = 0, method = @MethodReference(method = "arithmetic", parameters = {int.class, int.class}, result = int.class))
        private InjectResult<Void> lowBinary() {
            trace++;
            return InjectResult.pass();
        }

        @Inject(at = At.JUMP, method = @MethodReference(method = "jump", parameters = int.class, result = int.class))
        private InjectResult<Void> onJump() {
            trace++;
            return InjectResult.pass();
        }

        @Inject(at = At.INVOKE, method = @MethodReference(method = "invoked", parameters = int.class, result = int.class))
        private InjectResult<Void> onInvoke() {
            trace++;
            return InjectResult.pass();
        }

        @Inject(at = At.RETURN, method = @MethodReference(method = "returns", parameters = int.class, result = int.class))
        private InjectResult<Integer> onReturn() {
            return InjectResult.stop(trace + 1);
        }

        @Inject(at = At.GET, index = 1, method = @MethodReference(method = "readField", result = int.class))
        private InjectResult<Void> onGet() {
            trace++;
            return InjectResult.pass();
        }

        @Inject(at = At.PUT, method = @MethodReference(method = "write", parameters = int.class, result = void.class))
        private InjectResult<Void> onPut() {
            trace++;
            return InjectResult.pass();
        }

        @Inject(at = At.NEW, method = @MethodReference(method = "create", result = int.class))
        private InjectResult<Void> onNew() {
            trace++;
            return InjectResult.pass();
        }

        @Inject(at = At.THROW, method = @MethodReference(method = "fail", result = void.class))
        private InjectResult<Void> onThrow() {
            trace++;
            return InjectResult.pass();
        }

        @Extend public int extended(int value) {
            return value + 1;
        }
    }

    @Modify(Target.class)
    public abstract static class ConstructorMixin {
        @Extend private int constructorHits;

        @Inject(at = At.HEAD, method = @MethodReference(method = "<init>", parameters = {
                double.class, double.class, double.class, double.class, double.class, double.class
        }))
        private InjectResult<Void> onTest() {
            constructorHits++;
            return InjectResult.pass();
        }
    }

    @Modify(Target.class)
    public abstract static class ConstructorArgMixin {
        @Extend private double minXSeen;

        @Inject(at = At.HEAD, method = @MethodReference(method = "<init>", parameters = {
                double.class, double.class, double.class, double.class, double.class, double.class
        }))
        private InjectResult<Void> onTest(@io.byteops.modify.Arg(0) double minX) {
            minXSeen = minX;
            return InjectResult.pass();
        }
    }

    @Modify(Target.class)
    public abstract static class StaticMixin {
        @Extend private static int floorHits;

        @Inject(at = At.HEAD, method = @MethodReference(method = "floor", parameters = double.class, result = int.class))
        private static InjectResult<Void> onFloor(@io.byteops.modify.Arg(0) double num) {
            floorHits++;
            return InjectResult.pass();
        }
    }

    @Modify(Target.class)
    public abstract static class WidenMixin {
        @Extend private int laddHits;
        @Extend private int conversionHits;

        @Inject(at = At.BINARY, index = 1, method = @MethodReference(method = "widen", parameters = {int.class, long.class}, result = int.class))
        private InjectResult<Void> onAdd() {
            laddHits++;
            return InjectResult.pass();
        }

        @Inject(at = At.BINARY, index = 2, method = @MethodReference(method = "widen", parameters = {int.class, long.class}, result = int.class))
        private InjectResult<Void> onConversion() {
            conversionHits++;
            return InjectResult.pass();
        }
    }
    @Modify(Target.class)
    public abstract static class SignatureMixin {
        @Extend private int mixedSum;

        @Inject(at = At.RETURN, method = @MethodReference(method = "combine", parameters = {int.class, long.class}, result = int.class))
        private InjectResult<Void> ordered(@io.byteops.modify.Local(0) int local,
                                           @io.byteops.modify.Arg(0) int first,
                                           @io.byteops.modify.Arg(1) long second) {
            mixedSum = local * 1000 + first * 10 + (int) second;
            return InjectResult.pass();
        }

        @Inject(at = At.RETURN, method = @MethodReference(method = "combine", parameters = {int.class, long.class}, result = int.class))
        private InjectResult<Void> unannotated(@io.byteops.modify.Arg(0) int first, int missing) {
            return InjectResult.pass();
        }

        @Inject(at = At.RETURN, method = @MethodReference(method = "combine", parameters = {int.class, long.class}, result = int.class))
        private InjectResult<Void> argTypeMismatch(@io.byteops.modify.Arg(0) long first) {
            return InjectResult.pass();
        }

        @Inject(at = At.RETURN, method = @MethodReference(method = "combine", parameters = {int.class, long.class}, result = int.class))
        private InjectResult<Void> argOutOfBounds(@io.byteops.modify.Arg(5) int first) {
            return InjectResult.pass();
        }

        @Inject(at = At.RETURN, method = @MethodReference(method = "combine", parameters = {int.class, long.class}, result = int.class))
        private InjectResult<Void> localTypeMismatch(@io.byteops.modify.Local(0) long local) {
            return InjectResult.pass();
        }

        @Inject(at = At.RETURN, method = @MethodReference(method = "combine", parameters = {int.class, long.class}, result = int.class))
        private InjectResult<Void> localOutOfBounds(@io.byteops.modify.Local(9) int local) {
            return InjectResult.pass();
        }
    }

    @Modify(Target.class)
    public abstract static class HeadLocalMixin {
        @Inject(at = At.HEAD, method = @MethodReference(method = "combine", parameters = {int.class, long.class}, result = int.class))
        private InjectResult<Void> onHead(@io.byteops.modify.Local(0) int local) {
            return InjectResult.pass();
        }
    }

    @Modify(Target.class)
    public abstract static class BadMixin {
        @Inject(at = At.HEAD, method = @MethodReference(method = "missing"))
        private InjectResult<Void> bad() {
            return InjectResult.pass();
        }
    }

    public static class Target {
        private int value = 5;

        public Target() {
        }

        public Target(double x1, double y1, double z1, double x2, double y2, double z2) {
            this.value = (int) (x1 + y1 + z1 + x2 + y2 + z2);
        }

        public static int floor(double num) {
            int floor = (int) num;
            return (double) floor == num ? floor : floor - (int) (Double.doubleToRawLongBits(num) >>> 63);
        }

        public int arithmetic(int a, int b) {
            return a + b;
        }

        public int widen(int a, long b) {
            return (int) (a + b);
        }

        public int combine(int first, long second) {
            int local = (int) (first + second);
            return local * 2;
        }
        public int jump(int a) {
            if (a > 0) return a;
            return -a;
        }

        public int invoked(int a) {
            return helper(a) + a;
        }

        private int helper(int a) {
            return a * 3;
        }

        public int returns(int a) {
            return a + 1;
        }

        public int readField() {
            return this.value;
        }

        public void write(int value) {
            this.value = value;
        }

        public int create() {
            return new Object() != null ? 1 : 0;
        }

        public void fail() {
            throw new IllegalStateException("expected");
        }

        public void run() {
        }
    }

    public interface MissingInterface {
        void missing();
    }

    private static final class ChildLoader extends ClassLoader {
        private final byte[] targetBytes;

        ChildLoader(byte[] targetBytes) {
            super(InjectionEngineTest.class.getClassLoader());
            this.targetBytes = targetBytes;
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (!name.equals(Target.class.getName())) return super.loadClass(name, resolve);
            synchronized (getClassLoadingLock(name)) {
                Class<?> loaded = findLoadedClass(name);
                if (loaded == null) loaded = findClass(name);
                if (resolve) resolveClass(loaded);
                return loaded;
            }
        }

        @Override
        protected Class<?> findClass(String name) throws ClassNotFoundException {
            if (!name.equals(Target.class.getName())) throw new ClassNotFoundException(name);
            return defineClass(name, targetBytes, 0, targetBytes.length);
        }
    }
}
