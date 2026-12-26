package io.byteops.internal.format.functional;

import io.byteops.internal.InternalBootManager;
import io.byteops.internal.exceptions.ModifyFormatException;
import io.byteops.internal.exceptions.ModifyInternalException;
import io.byteops.internal.format.FunctionalModifier;
import io.byteops.internal.format.marker.MarkerFlags;
import io.byteops.internal.format.marker.MarkerResolver;
import io.byteops.internal.format.marker.MemberKind;
import io.byteops.internal.instrumentation.JarClassLoader;
import io.byteops.internal.util.DescriptorFormat;
import org.jetbrains.annotations.ApiStatus;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;

import java.io.PrintStream;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@ApiStatus.Internal
public final class ExtendField implements FunctionalModifier {
    private final Field field;
    private final Class<?> targetClass;
    private final FieldNode template;
    private final String targetName;
    private final String sourceOwner;
    private final String targetOwner;
    private final MarkerFlags markers;

    public ExtendField(Field field, Class<?> targetClass) {
        this(field, targetClass, MarkerFlags.EMPTY);
    }

    public ExtendField(Field field, Class<?> targetClass, MarkerFlags markers) {
        this.field = field;
        this.targetClass = targetClass;
        this.markers = markers == null ? MarkerFlags.EMPTY : markers;
        this.sourceOwner = field == null ? null : internalName(field.getDeclaringClass());
        this.targetOwner = targetClass == null ? null : internalName(targetClass);
        this.targetName = field == null ? null : field.getName() + "$" + UUID.randomUUID().toString().replace("-", "");
        this.template = readTemplate(field);
    }

    public Field getField() {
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

            if (targetClass == null) throw new ModifyFormatException("target class is null for field " + (field == null ? "<null>" : field.getName()));
            if (field == null || targetName == null) throw new ModifyFormatException("extend field is null");
            if (targetClass.isPrimitive() || targetClass.isArray() || targetClass.isAnnotation()) throw new ModifyFormatException("target class is not a normal class: " + targetClass.getName());
            if (!targetClass.getName().replace('.', '/').equals(classNode.name)) throw new ModifyFormatException("target class mismatch: expected " + targetClass.getName() + ", got " + classNode.name.replace('/', '.'));
            if ((classNode.access & Opcodes.ACC_MODULE) != 0 || (classNode.access & Opcodes.ACC_ANNOTATION) != 0) throw new ModifyFormatException("cannot extend annotation/module: " + classNode.name);

            FieldNode fieldNode = copyTemplate();
            MarkerResolver.validateAccess(MemberKind.FIELD, fieldNode.access, classNode.name + "." + fieldNode.name);
            boolean targetIsInterface = targetClass.isInterface() || (classNode.access & Opcodes.ACC_INTERFACE) != 0;
            if (targetIsInterface) {
                int required = Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_FINAL;
                if ((fieldNode.access & required) != required) throw new ModifyFormatException("interface field must be public static final: " + fieldNode.name);
            }

            for (FieldNode existing : classNode.fields) {
                if (!existing.name.equals(fieldNode.name)) continue;
                if (existing.desc.equals(fieldNode.desc)) return classBytes;
                throw new ModifyFormatException("field name conflict in target: " + fieldNode.name + ":" + existing.desc);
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
            throw new ModifyInternalException(t, "failed to add @Extend field " + (field == null ? "<null>" : field.getName()) + " to " + (targetClass == null ? "<null>" : targetClass.getName()));
        }
    }

    private FieldNode readTemplate(Field field) {
        try {
            JarClassLoader loader = JarClassLoader.getInstance();
            if (loader == null) return null;
            byte[] bytes = loader.getClassBytes(field.getDeclaringClass().getName());
            if (bytes == null) return null;

            ClassNode classNode = new ClassNode();
            new ClassReader(bytes).accept(classNode, 0);
            String fieldDesc = DescriptorFormat.getDescriptor(field.getType());

            for (FieldNode candidate : classNode.fields) if (candidate.name.equals(field.getName()) && candidate.desc.equals(fieldDesc)) return candidate;
        } catch (Throwable t) {
            log(t);
        }
        return null;
    }

    private FieldNode copyTemplate() {
        String fieldDesc = remapDescriptor(DescriptorFormat.getDescriptor(field.getType()));
        FieldNode copy;
        if (template == null) {
            copy = new FieldNode(DescriptorFormat.getAccessModifiers(field), targetName, fieldDesc, null, null);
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

    private static String internalName(Class<?> type) {
        return type == null ? null : type.getName().replace('.', '/');
    }

    private void removeByteOpsAnnotations(List<org.objectweb.asm.tree.AnnotationNode> annotations) {
        if (annotations == null) return;
        annotations.removeIf(annotation -> annotation.desc != null && annotation.desc.startsWith("Lio/byteops/modify/"));
    }
    private void log(Throwable throwable) {
        PrintStream stream = InternalBootManager.getInstance().getPrintStream();
        if (stream == null) stream = System.out;
        stream.println("[ByteOps][ExtendField] failed to add field " + (field == null ? "<null>" : field.getName()));
        if (throwable != null) throwable.printStackTrace(stream);
    }
}