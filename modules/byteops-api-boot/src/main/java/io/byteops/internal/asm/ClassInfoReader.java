package io.byteops.internal.asm;

import org.jetbrains.annotations.ApiStatus;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Builds {@link ClassInfo} from raw class bytes. Never loads the class, never runs its static initializer:
 * only the class header, the declared members and their annotations are read.
 */
@ApiStatus.Internal
public final class ClassInfoReader {
    private static final int READ_FLAGS = ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES;

    public static ClassInfo read(byte[] bytecode) {
        if (bytecode == null || bytecode.length == 0) throw new IllegalArgumentException("class bytecode is empty");
        Collector collector = new Collector();
        new ClassReader(bytecode).accept(collector, READ_FLAGS);
        return collector.toClassInfo();
    }

    private ClassInfoReader() {}

    private static final class Collector extends ClassVisitor {
        private String name;
        private int access;
        private String superName;
        private List<String> interfaces = Collections.emptyList();
        private final Map<String, AnnotationData> annotations = new LinkedHashMap<>();
        private final List<FieldInfo> fields = new ArrayList<>();
        private final List<MethodInfo> methods = new ArrayList<>();

        private Collector() {
            super(Opcodes.ASM9);
        }

        @Override
        public void visit(int version, int access, String name, String signature, String superName, String[] interfaces) {
            this.name = name;
            this.access = access;
            this.superName = superName;
            this.interfaces = interfaces == null ? Collections.<String>emptyList() : Arrays.asList(interfaces);
        }

        @Override
        public AnnotationVisitor visitAnnotation(String descriptor, boolean visible) {
            return new AnnotationBuilder(descriptor, data -> annotations.put(data.descriptor(), data));
        }

        @Override
        public FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
            return new FieldCollector(this.name, access, name, descriptor, fields);
        }

        @Override
        public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
            return new MethodCollector(this.name, access, name, descriptor, methods);
        }

        private ClassInfo toClassInfo() {
            return new ClassInfo(name, access, superName, interfaces, fields, methods, annotations);
        }
    }

    private static final class FieldCollector extends FieldVisitor {
        private final String owner;
        private final int access;
        private final String name;
        private final String descriptor;
        private final List<FieldInfo> sink;
        private final Map<String, AnnotationData> annotations = new LinkedHashMap<>();

        private FieldCollector(String owner, int access, String name, String descriptor, List<FieldInfo> sink) {
            super(Opcodes.ASM9);
            this.owner = owner;
            this.access = access;
            this.name = name;
            this.descriptor = descriptor;
            this.sink = sink;
        }

        @Override
        public AnnotationVisitor visitAnnotation(String descriptor, boolean visible) {
            return new AnnotationBuilder(descriptor, data -> annotations.put(data.descriptor(), data));
        }

        @Override
        public void visitEnd() {
            sink.add(new FieldInfo(owner, name, descriptor, access, annotations));
        }
    }

    private static final class MethodCollector extends MethodVisitor {
        private final String owner;
        private final int access;
        private final String name;
        private final String descriptor;
        private final List<MethodInfo> sink;
        private final Map<String, AnnotationData> annotations = new LinkedHashMap<>();
        private final Map<Integer, Map<String, AnnotationData>> parameterAnnotations = new LinkedHashMap<>();

        private MethodCollector(String owner, int access, String name, String descriptor, List<MethodInfo> sink) {
            super(Opcodes.ASM9);
            this.owner = owner;
            this.access = access;
            this.name = name;
            this.descriptor = descriptor;
            this.sink = sink;
        }

        @Override
        public AnnotationVisitor visitAnnotation(String descriptor, boolean visible) {
            return new AnnotationBuilder(descriptor, data -> annotations.put(data.descriptor(), data));
        }

        @Override
        public AnnotationVisitor visitParameterAnnotation(int parameter, String descriptor, boolean visible) {
            Map<String, AnnotationData> collected = parameterAnnotations.get(parameter);
            if (collected == null) {
                collected = new LinkedHashMap<>();
                parameterAnnotations.put(parameter, collected);
            }
            final Map<String, AnnotationData> target = collected;
            return new AnnotationBuilder(descriptor, data -> target.put(data.descriptor(), data));
        }

        @Override
        public void visitEnd() {
            Type[] argumentTypes = Type.getArgumentTypes(descriptor);
            List<ParameterInfo> parameters = new ArrayList<>(argumentTypes.length);
            for (int i = 0; i < argumentTypes.length; i++) {
                parameters.add(new ParameterInfo(i, argumentTypes[i].getDescriptor(), parameterAnnotations.get(i)));
            }
            sink.add(new MethodInfo(owner, name, descriptor, access, annotations, parameters));
        }
    }

    private static final class AnnotationBuilder extends AnnotationVisitor {
        private final String descriptor;
        private final Consumer<AnnotationData> sink;
        private final Map<String, Object> values = new LinkedHashMap<>();

        private AnnotationBuilder(String descriptor, Consumer<AnnotationData> sink) {
            super(Opcodes.ASM9);
            this.descriptor = descriptor;
            this.sink = sink;
        }

        @Override
        public void visit(String name, Object value) {
            values.put(name, value);
        }

        @Override
        public void visitEnum(String name, String descriptor, String value) {
            values.put(name, new AnnotationData.EnumConstant(descriptor, value));
        }

        @Override
        public AnnotationVisitor visitAnnotation(String name, String descriptor) {
            return new AnnotationBuilder(descriptor, data -> values.put(name, data));
        }

        @Override
        public AnnotationVisitor visitArray(String name) {
            List<Object> items = new ArrayList<>();
            values.put(name, items);
            return new ArrayBuilder(items);
        }

        @Override
        public void visitEnd() {
            sink.accept(new AnnotationData(descriptor, values));
        }
    }

    private static final class ArrayBuilder extends AnnotationVisitor {
        private final List<Object> items;

        private ArrayBuilder(List<Object> items) {
            super(Opcodes.ASM9);
            this.items = items;
        }

        @Override
        public void visit(String name, Object value) {
            items.add(value);
        }

        @Override
        public void visitEnum(String name, String descriptor, String value) {
            items.add(new AnnotationData.EnumConstant(descriptor, value));
        }

        @Override
        public AnnotationVisitor visitAnnotation(String name, String descriptor) {
            return new AnnotationBuilder(descriptor, items::add);
        }

        @Override
        public AnnotationVisitor visitArray(String name) {
            List<Object> nested = new ArrayList<>();
            items.add(nested);
            return new ArrayBuilder(nested);
        }
    }
}
