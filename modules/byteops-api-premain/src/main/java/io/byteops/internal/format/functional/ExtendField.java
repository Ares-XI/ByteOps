package io.byteops.internal.format.functional;

import io.byteops.internal.InternalBootManager;
import io.byteops.internal.asm.ClassInfo;
import io.byteops.internal.asm.FieldInfo;
import io.byteops.internal.exceptions.ModifyFormatException;
import io.byteops.internal.exceptions.ModifyInternalException;
import io.byteops.internal.format.FunctionalModifier;
import io.byteops.internal.format.marker.MarkerFlags;
import io.byteops.internal.instrumentation.ClassBytes;
import io.byteops.internal.util.ClassLoaderExtend;
import org.jetbrains.annotations.ApiStatus;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;

import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

@ApiStatus.Internal
public final class ExtendField implements FunctionalModifier {
    private static final int COPIED_ACCESS = Opcodes.ACC_PUBLIC | Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED
            | Opcodes.ACC_STATIC | Opcodes.ACC_FINAL | Opcodes.ACC_VOLATILE | Opcodes.ACC_TRANSIENT;

    private final FieldInfo field;
    private final ClassInfo targetClass;
    private final FieldNode template;
    private final String targetName;
    private final String sourceOwner;
    private final String targetOwner;
    private final MarkerFlags markers;

    public ExtendField(FieldInfo field, ClassInfo targetClass) {
        this(field, targetClass, MarkerFlags.EMPTY);
    }

    public ExtendField(FieldInfo field, ClassInfo targetClass, MarkerFlags markers) {
        this.field = field;
        this.targetClass = targetClass;
        this.markers = markers == null ? MarkerFlags.EMPTY : markers;
        this.sourceOwner = field == null ? null : field.owner();
        this.targetOwner = targetClass == null ? null : targetClass.internalName();
        // A public field keeps its declared name: it is reachable from outside the class (the
        // compile-time stub and the instrumented class must expose the very same name). Non-public
        // fields get a deterministic suffix so that they never collide with the members of the
        // target class.
        this.targetName = field == null ? null
                : (field.access() & Opcodes.ACC_PUBLIC) != 0
                        ? field.name()
                        : field.name() + "$" + suffix(targetClass, field);
        this.template = readTemplate(field);
    }

    /**
     * Deterministic suffix of the generated field name: the same target field always gets the same
     * name, no matter in which process (the compile-time stubs generator and the runtime agent must
     * agree, otherwise the transformed class of the stubs and the instrumented class of the JVM
     * disagree about the field name). A random suffix used to make them differ on every run.
     */
    private static String suffix(ClassInfo targetClass, FieldInfo field) {
        String owner = targetClass == null ? "" : targetClass.internalName();
        String key = owner + "#" + field.name() + ":" + field.desc();
        return ClassLoaderExtend.sha256(key.getBytes(StandardCharsets.UTF_8)).substring(0, 16);
    }

    public FieldInfo fieldInfo() {
        return field;
    }

    public String getTargetName() {
        return targetName;
    }

    @Override
    public byte[] modify(byte[] classBytes) {
        if (classBytes == null || classBytes.length == 0) return classBytes;

        try {
            ClassReader reader = new ClassReader(classBytes);
            ClassNode classNode = new ClassNode();
            reader.accept(classNode, 0);

            if (targetClass == null) throw new ModifyFormatException("target class is null for field " + (field == null ? "<null>" : field.name()));
            if (field == null || targetName == null) throw new ModifyFormatException("extend field is null");
            if (targetClass.isAnnotation()) throw new ModifyFormatException("target class is not a normal class: " + targetClass.binaryName());
            if (!targetClass.internalName().equals(classNode.name)) throw new ModifyFormatException("target class mismatch: expected " + targetClass.binaryName() + ", got " + classNode.name.replace('/', '.'));
            if ((classNode.access & Opcodes.ACC_MODULE) != 0 || (classNode.access & Opcodes.ACC_ANNOTATION) != 0) throw new ModifyFormatException("cannot extend annotation/module: " + classNode.name);

            FieldNode fieldNode = copyTemplate();
            boolean targetIsInterface = targetClass.isInterface() || (classNode.access & Opcodes.ACC_INTERFACE) != 0;
            if (targetIsInterface) {
                int required = Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_FINAL;
                if ((fieldNode.access & required) != required) throw new ModifyFormatException("interface field must be public static final: " + fieldNode.name);
            }

            for (FieldNode existing : classNode.fields) {
                if (existing.name.equals(fieldNode.name)) {
                    // Same name and descriptor: the field has already been added by this modifier.
                    if (existing.desc.equals(fieldNode.desc)) return classBytes;
                    throw new ModifyFormatException("field name conflict in target: " + fieldNode.name + ":" + existing.desc);
                }
                // A public @Extend field keeps its declared name, so the check above already handled
                // the collision; for the suffixed names this one catches a target member with the
                // original name.
                if (existing.name.equals(field.name())) throw new ModifyFormatException("field already exists in target: " + classNode.name.replace('/', '.') + "." + field.name());
            }

            classNode.fields.add(fieldNode);

            ClassWriter writer = new ClassWriter(reader, 0);
            classNode.accept(writer);
            return writer.toByteArray();
        } catch (ModifyFormatException e) {
            log(e);
            throw e;
        } catch (Throwable t) {
            log(t);
            throw new ModifyInternalException(t, "failed to add @Extend field " + (field == null ? "<null>" : field.name()) + " to " + (targetClass == null ? "<null>" : targetClass.binaryName()));
        }
    }

    private FieldNode readTemplate(FieldInfo field) {
        try {
            if (field == null) return null;
            byte[] bytes = ClassBytes.read(field.owner());
            if (bytes == null) return null;

            ClassNode classNode = new ClassNode();
            new ClassReader(bytes).accept(classNode, 0);

            for (FieldNode candidate : classNode.fields) if (candidate.name.equals(field.name()) && candidate.desc.equals(field.desc())) return candidate;
        } catch (Throwable t) {
            log(t);
        }
        return null;
    }

    private FieldNode copyTemplate() {
        String fieldDesc = remapDescriptor(field.desc());
        FieldNode copy;
        if (template == null) {
            copy = new FieldNode(field.access() & COPIED_ACCESS, targetName, fieldDesc, null, null);
        } else {
            copy = new FieldNode(template.access, targetName, fieldDesc, remapSignature(template.signature), remapConstant(template.value));
            copy.visibleAnnotations = copyAnnotations(template.visibleAnnotations);
            copy.invisibleAnnotations = copyAnnotations(template.invisibleAnnotations);
            copy.visibleTypeAnnotations = copyTypeAnnotations(template.visibleTypeAnnotations);
            copy.invisibleTypeAnnotations = copyTypeAnnotations(template.invisibleTypeAnnotations);
            removeByteOpsAnnotations(copy.visibleAnnotations);
            removeByteOpsAnnotations(copy.invisibleAnnotations);
        }

        copy.access = markers.apply(copy.access);
        if ((markers.remove() & Opcodes.ACC_FINAL) != 0 && (copy.access & Opcodes.ACC_STATIC) != 0) copy.value = null;
        return copy;
    }

    private List<org.objectweb.asm.tree.AnnotationNode> copyAnnotations(List<org.objectweb.asm.tree.AnnotationNode> annotations) {
        if (annotations == null) return null;
        List<org.objectweb.asm.tree.AnnotationNode> result = new ArrayList<>(annotations.size());
        for (org.objectweb.asm.tree.AnnotationNode annotation : annotations) {
            org.objectweb.asm.tree.AnnotationNode copy = new org.objectweb.asm.tree.AnnotationNode(annotation.desc);
            copy.values = remapAnnotationValues(annotation.values);
            result.add(copy);
        }
        return result;
    }

    private List<org.objectweb.asm.tree.TypeAnnotationNode> copyTypeAnnotations(List<org.objectweb.asm.tree.TypeAnnotationNode> annotations) {
        if (annotations == null) return null;
        List<org.objectweb.asm.tree.TypeAnnotationNode> result = new ArrayList<>(annotations.size());
        for (org.objectweb.asm.tree.TypeAnnotationNode annotation : annotations) {
            org.objectweb.asm.tree.TypeAnnotationNode copy = new org.objectweb.asm.tree.TypeAnnotationNode(annotation.typeRef, annotation.typePath, annotation.desc);
            copy.values = remapAnnotationValues(annotation.values);
            result.add(copy);
        }
        return result;
    }

    private List<Object> remapAnnotationValues(List<Object> values) {
        if (values == null) return null;
        List<Object> result = new ArrayList<>(values.size());
        for (Object value : values) result.add(remapConstant(value));
        return result;
    }

    private Object remapConstant(Object value) {
        if (value instanceof Type) return remapType((Type) value);
        if (value instanceof Handle) {
            Handle handle = (Handle) value;
            return new Handle(handle.getTag(), remapInternalName(handle.getOwner()), handle.getName(), remapDescriptor(handle.getDesc()), handle.isInterface());
        }
        if (value instanceof ConstantDynamic) {
            ConstantDynamic dynamic = (ConstantDynamic) value;
            Object[] args = new Object[dynamic.getBootstrapMethodArgumentCount()];
            for (int i = 0; i < args.length; i++) args[i] = remapConstant(dynamic.getBootstrapMethodArgument(i));
            return new ConstantDynamic(dynamic.getName(), remapDescriptor(dynamic.getDescriptor()), (Handle) remapConstant(dynamic.getBootstrapMethod()), args);
        }
        if (value instanceof List) {
            List<?> source = (List<?>) value;
            List<Object> result = new ArrayList<>(source.size());
            for (Object item : source) result.add(remapConstant(item));
            return result;
        }
        return value;
    }

    private Type remapType(Type type) {
        if (type == null) return null;
        if (type.getSort() == Type.OBJECT && sourceOwner != null && type.getInternalName().equals(sourceOwner)) return Type.getObjectType(targetOwner);
        if (type.getSort() == Type.ARRAY) return Type.getType(remapDescriptor(type.getDescriptor()));
        if (type.getSort() == Type.METHOD) return Type.getMethodType(remapDescriptor(type.getDescriptor()));
        return type;
    }

    private String remapDescriptor(String descriptor) {
        if (descriptor == null || sourceOwner == null || targetOwner == null) return descriptor;
        return descriptor.replace("L" + sourceOwner + ";", "L" + targetOwner + ";");
    }

    private String remapSignature(String signature) {
        if (signature == null || sourceOwner == null || targetOwner == null) return signature;
        return signature.replace("L" + sourceOwner + ";", "L" + targetOwner + ";");
    }

    private String remapInternalName(String name) {
        if (name == null || sourceOwner == null || targetOwner == null) return name;
        return name.equals(sourceOwner) ? targetOwner : name;
    }

    private void removeByteOpsAnnotations(List<org.objectweb.asm.tree.AnnotationNode> annotations) {
        if (annotations == null) return;
        annotations.removeIf(annotation -> annotation.desc != null && annotation.desc.startsWith("Lio/byteops/modify/"));
    }

    private void log(Throwable throwable) {
        PrintStream stream = InternalBootManager.getInstance().getPrintStream();
        if (stream == null) stream = System.out;
        stream.println("[ByteOps][ExtendField] failed to add field " + (field == null ? "<null>" : field.name()));
        if (throwable != null) throwable.printStackTrace(stream);
    }
}
