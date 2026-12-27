package io.byteops.internal.format.functional;

import io.byteops.internal.InternalBootManager;
import io.byteops.internal.exceptions.ModifyFormatException;
import io.byteops.internal.exceptions.ModifyInternalException;
import io.byteops.internal.format.marker.MarkerFlags;
import io.byteops.internal.util.MemberMapping;
import io.byteops.internal.format.data.ProvideField;
import io.byteops.internal.format.data.ProvideMethod;
import io.byteops.internal.instrumentation.JarClassLoader;
import io.byteops.internal.util.DescriptorFormat;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

import java.io.PrintStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.*;

final class ExtendMethodProcessor {
    private static final String LAMBDA_PREFIX = "lambda$";
    private static final int CONSTRUCTOR_ACCESS_MASK = Opcodes.ACC_PUBLIC | Opcodes.ACC_PROTECTED | Opcodes.ACC_PRIVATE | Opcodes.ACC_VARARGS | Opcodes.ACC_SYNTHETIC;

    private final String sourceName;
    private final String sourceDescriptor;
    private final boolean constructor;
    private final Class<?> targetClass;
    private final String sourceOwner;
    private final String targetOwner;
    private final byte[] sourceClassBytes;
    private final MarkerFlags markers;
    private volatile Throwable preparationError;

    private final Map<MemberKey, MemberMapping> fieldTargets = new HashMap<>();
    private final Map<MemberKey, String> methodTargets = new HashMap<>();

    ExtendMethodProcessor(Method sourceMethod, Class<?> targetClass, ProvideField[] provideFields, ExtendField[] extendFields, ProvideMethod[] provideMethods, MarkerFlags markers) {
        this(sourceMethod == null ? null : sourceMethod.getDeclaringClass(),
                sourceMethod == null ? null : sourceMethod.getName(),
                sourceMethod == null ? null : DescriptorFormat.getMethodDescriptor(sourceMethod),
                false, targetClass, provideFields, extendFields, provideMethods, markers);
    }

    ExtendMethodProcessor(Constructor<?> sourceConstructor, Class<?> targetClass, ProvideField[] provideFields, ExtendField[] extendFields, ProvideMethod[] provideMethods, MarkerFlags markers) {
        this(sourceConstructor == null ? null : sourceConstructor.getDeclaringClass(),
                "<init>",
                sourceConstructor == null ? null : DescriptorFormat.getConstructorDescriptor(sourceConstructor),
                true, targetClass, provideFields, extendFields, provideMethods, markers);
    }

    private ExtendMethodProcessor(Class<?> sourceClass, String sourceName, String sourceDescriptor, boolean constructor, Class<?> targetClass, ProvideField[] provideFields, ExtendField[] extendFields, ProvideMethod[] provideMethods, MarkerFlags markers) {
        this.sourceName = sourceName;
        this.sourceDescriptor = sourceDescriptor;
        this.constructor = constructor;
        this.targetClass = targetClass;
        this.markers = markers == null ? MarkerFlags.EMPTY : markers;
        this.sourceOwner = sourceClass == null ? null : internalName(sourceClass);
        this.targetOwner = targetClass == null ? null : internalName(targetClass);

        byte[] bytes = null;
        try {
            JarClassLoader loader = JarClassLoader.getInstance();
            if (loader != null && sourceClass != null) bytes = loader.getClassBytes(sourceClass.getName());
        } catch (Throwable t) {
            log("cannot read source class: " + (sourceClass == null ? "<null>" : sourceClass.getName()), t);
        }
        this.sourceClassBytes = bytes;

        try {
            addMethodTarget(sourceOwner, sourceName, sourceDescriptor);
            if (provideMethods != null) for (ProvideMethod method : provideMethods) addMethodTarget(method.method());
            if (provideFields != null) for (ProvideField field : provideFields) addFieldTarget(field.field());
            if (extendFields != null) for (ExtendField field : extendFields) addFieldTarget(field);
        } catch (Throwable t) {
            this.preparationError = t;
            log("failed to prepare member mappings for " + describeSource(), t);
        }
    }

    void registerExtendMethods(ExtendMethod[] allExtendMethods) {
        if (allExtendMethods == null) return;
        for (ExtendMethod extendMethod : allExtendMethods) {
            if (extendMethod == null || extendMethod.getMethod() == null) continue;
            try {
                addMethodTarget(extendMethod.getMethod());
            } catch (Throwable t) {
                log("failed to register extend method " + extendMethod.getMethod(), t);
            }
        }
    }

    void registerConstructors(ExtendConstructor[] allConstructors) {
        if (allConstructors == null) return;
        for (ExtendConstructor extendConstructor : allConstructors) {
            if (extendConstructor == null || extendConstructor.getConstructor() == null) continue;
            try {
                Constructor<?> source = extendConstructor.getConstructor();
                addMethodTarget(internalName(source.getDeclaringClass()), "<init>", DescriptorFormat.getConstructorDescriptor(source));
            } catch (Throwable t) {
                log("failed to register @Constructor " + extendConstructor.getConstructor(), t);
            }
        }
    }

    byte[] apply(byte[] targetClassBytes) {
        if (targetClassBytes == null || targetClassBytes.length == 0) return targetClassBytes;
        if (preparationError != null) throw new ModifyInternalException(preparationError, "failed to prepare " + describeSource());
        if (targetClass == null || targetOwner == null) throw new ModifyInternalException("target class is unavailable for " + describeSource());
        if (sourceClassBytes == null) throw new ModifyInternalException("source bytecode is unavailable for " + describeSource());

        try {
            ClassReader targetReader = new ClassReader(targetClassBytes);
            ClassNode targetNode = new ClassNode();
            targetReader.accept(targetNode, 0);

            if ((targetNode.access & Opcodes.ACC_MODULE) != 0 || (targetNode.access & Opcodes.ACC_ANNOTATION) != 0) throw new ModifyFormatException("cannot extend annotation/module: " + targetNode.name);
            if (!targetNode.name.equals(targetOwner)) throw new ModifyFormatException("target class mismatch: expected " + targetOwner + ", got " + targetNode.name);

            if (findMethod(targetNode, sourceName, sourceDescriptor) != null) {
                throw new ModifyFormatException(constructor
                        ? "constructor already exists in target: " + sourceName + sourceDescriptor
                        : "method already exists in target: " + sourceName + sourceDescriptor);
            }

            ClassNode sourceNode = new ClassNode();
            new ClassReader(sourceClassBytes).accept(sourceNode, 0);

            MethodNode template = findMethod(sourceNode, sourceName, sourceDescriptor);
            if (template == null) throw new ModifyInternalException("source " + (constructor ? "constructor" : "method") + " not found: " + sourceName + sourceDescriptor);
            if ((template.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE)) != 0) throw new ModifyFormatException((constructor ? "@Constructor cannot be abstract/native: " : "@Extend method cannot be abstract/native: ") + describeSource());

            if (constructor) {
                if ((targetNode.access & (Opcodes.ACC_INTERFACE | Opcodes.ACC_ANNOTATION | Opcodes.ACC_ENUM | Opcodes.ACC_MODULE)) != 0) throw new ModifyFormatException("cannot add a constructor to interface/annotation/enum/module: " + targetNode.name);
                if (!template.name.equals("<init>")) throw new ModifyFormatException("@Constructor must be applied to a constructor: " + describeSource());
                String sourceSuperName = sourceNode.superName;
                String targetSuperName = targetNode.superName;
                if (sourceSuperName == null ? targetSuperName != null : !sourceSuperName.equals(targetSuperName)) throw new ModifyFormatException("@Constructor requires the modify class superclass (" + sourceSuperName + ") to match the target superclass (" + targetSuperName + ")");
            } else {
                if (template.name.equals("<init>") || template.name.equals("<clinit>")) throw new ModifyFormatException("@Extend cannot be applied to constructors");
                if ((targetNode.access & Opcodes.ACC_INTERFACE) != 0 && (template.access & Opcodes.ACC_STATIC) == 0) throw new ModifyFormatException("instance @Extend method cannot be added to an interface: " + describeSource());
            }

            stripByteOpsAnnotations(template);

            Map<String, MethodNode> helpers = new LinkedHashMap<>();
            Set<String> visiting = new HashSet<>();
            remapMethod(template, sourceNode, helpers, visiting);

            if (constructor) template.access &= CONSTRUCTOR_ACCESS_MASK;
            else if (!markers.isEmpty()) template.access = markers.apply(template.access);

            targetNode.methods.add(template);
            for (MethodNode helper : helpers.values()) if (findMethod(targetNode, helper.name, helper.desc) == null) targetNode.methods.add(helper);

            ClassWriter writer = new ClassWriter(targetReader, 0);
            targetNode.accept(writer);
            return writer.toByteArray();
        } catch (ModifyFormatException | ModifyInternalException e) {
            log("failed to apply " + describeSource() + " in " + targetOwner, e);
            throw e;
        } catch (Throwable t) {
            log("failed to apply " + describeSource() + " in " + targetOwner, t);
            throw new ModifyInternalException(t, "failed to apply " + describeSource() + " in " + targetOwner);
        }
    }

    private String describeSource() {
        return (constructor ? "@Constructor " : "@Extend ") + sourceOwner + "." + sourceName + sourceDescriptor;
    }

    private void stripByteOpsAnnotations(MethodNode method) {
        removeByteOpsAnnotations(method.visibleAnnotations);
        removeByteOpsAnnotations(method.invisibleAnnotations);
        if (method.visibleParameterAnnotations != null) for (List<AnnotationNode> annotations : method.visibleParameterAnnotations) removeByteOpsAnnotations(annotations);
        if (method.invisibleParameterAnnotations != null) for (List<AnnotationNode> annotations : method.invisibleParameterAnnotations) removeByteOpsAnnotations(annotations);
    }

    private void removeByteOpsAnnotations(List<AnnotationNode> annotations) {
        if (annotations == null) return;
        annotations.removeIf(annotation -> annotation.desc != null && annotation.desc.startsWith("Lio/byteops/modify/"));
    }
    private void remapMethod(MethodNode method, ClassNode sourceNode, Map<String, MethodNode> helpers, Set<String> visiting) {
        String visitingKey = method.name + method.desc;
        if (!visiting.add(visitingKey)) return;

        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn instanceof MethodInsnNode) {
                remapMethodInsn((MethodInsnNode) insn, sourceNode, helpers, visiting);
            } else if (insn instanceof FieldInsnNode) {
                remapFieldInsn((FieldInsnNode) insn);
            } else if (insn instanceof InvokeDynamicInsnNode) {
                InvokeDynamicInsnNode indy = (InvokeDynamicInsnNode) insn;
                indy.desc = remapDescriptor(indy.desc);
                indy.bsm = remapHandle(indy.bsm, sourceNode, helpers, visiting);
                Object[] args = indy.bsmArgs == null ? new Object[0] : indy.bsmArgs;
                for (int i = 0; i < args.length; i++) args[i] = remapConstant(args[i], sourceNode, helpers, visiting);
                indy.bsmArgs = args;
            } else if (insn instanceof LdcInsnNode) {
                LdcInsnNode ldc = (LdcInsnNode) insn;
                ldc.cst = remapConstant(ldc.cst, sourceNode, helpers, visiting);
            } else if (insn instanceof TypeInsnNode) {
                remapTypeInsn((TypeInsnNode) insn);
            } else if (insn instanceof MultiANewArrayInsnNode) {
                MultiANewArrayInsnNode array = (MultiANewArrayInsnNode) insn;
                array.desc = remapDescriptor(array.desc);
            } else if (insn instanceof FrameNode) {
                FrameNode frame = (FrameNode) insn;
                frame.local = remapFrameTypes(frame.local);
                frame.stack = remapFrameTypes(frame.stack);
            }
        }

        for (TryCatchBlockNode block : method.tryCatchBlocks) block.type = remapInternalName(block.type);
        for (LocalVariableNode local : method.localVariables) {
            local.desc = remapDescriptor(local.desc);
            local.signature = remapGenericSignature(local.signature);
        }
        if (method.exceptions != null) method.exceptions.replaceAll(this::remapInternalName);
        method.desc = remapDescriptor(method.desc);
        method.signature = remapGenericSignature(method.signature);
        remapAnnotations(method.visibleAnnotations, sourceNode, helpers, visiting);
        remapAnnotations(method.invisibleAnnotations, sourceNode, helpers, visiting);
        remapParameterAnnotations(method.visibleParameterAnnotations, sourceNode, helpers, visiting);
        remapParameterAnnotations(method.invisibleParameterAnnotations, sourceNode, helpers, visiting);
        remapTypeAnnotations(method.visibleTypeAnnotations, sourceNode, helpers, visiting);
        remapTypeAnnotations(method.invisibleTypeAnnotations, sourceNode, helpers, visiting);
        visiting.remove(visitingKey);
    }

    private void remapMethodInsn(MethodInsnNode insn, ClassNode sourceNode, Map<String, MethodNode> helpers, Set<String> visiting) {
        String originalDesc = insn.desc;
        MemberKey key = new MemberKey(insn.owner, insn.name, originalDesc);
        String newOwner = methodTargets.get(key);
        insn.desc = remapDescriptor(insn.desc);
        if (newOwner != null) {
            insn.owner = newOwner;
            return;
        }
        if (!insn.owner.equals(sourceOwner)) return;

        MethodNode helper = findMethod(sourceNode, insn.name, originalDesc);
        if (helper == null || isNotSyntheticHelper(helper)) {
            if (insn.name.equals("<init>")) throw new ModifyFormatException("this(...) must delegate to another @Constructor: " + insn.owner + ".<init>" + originalDesc);
            throw new ModifyFormatException("unresolved @Extend method reference: " + insn.owner + "." + insn.name + insn.desc);
        }
        addHelper(helper, sourceNode, helpers, visiting);
        insn.owner = targetOwner;
    }

    private void remapFieldInsn(FieldInsnNode insn) {
        String originalDesc = insn.desc;
        MemberKey key = new MemberKey(insn.owner, insn.name, originalDesc);
        MemberMapping mapping = fieldTargets.get(key);
        insn.desc = remapDescriptor(insn.desc);
        if (mapping != null) {
            insn.owner = mapping.owner();
            insn.name = mapping.name();
            return;
        }
        if (insn.owner.equals(sourceOwner)) throw new ModifyFormatException("unresolved @Extend field reference: " + insn.owner + "." + insn.name + ":" + insn.desc);
    }

    private void remapTypeInsn(TypeInsnNode insn) {
        if (!insn.desc.equals(sourceOwner)) return;
        if (insn.getOpcode() == Opcodes.NEW) throw new ModifyFormatException("cannot instantiate source class inside @Extend method: " + insn.desc);
        insn.desc = targetOwner;
    }

    private Handle remapHandle(Handle handle, ClassNode sourceNode, Map<String, MethodNode> helpers, Set<String> visiting) {
        if (handle == null || !handle.getOwner().equals(sourceOwner)) return handle;

        MemberKey key = new MemberKey(handle.getOwner(), handle.getName(), handle.getDesc());
        boolean fieldHandle = handle.getTag() == Opcodes.H_GETFIELD || handle.getTag() == Opcodes.H_GETSTATIC || handle.getTag() == Opcodes.H_PUTFIELD || handle.getTag() == Opcodes.H_PUTSTATIC;
        if (fieldHandle) {
            MemberMapping mapping = fieldTargets.get(key);
            if (mapping != null) return new Handle(handle.getTag(), mapping.owner(), mapping.name(), remapDescriptor(handle.getDesc()), targetClass != null && targetClass.isInterface());
            throw new ModifyFormatException("unresolved @Extend field handle: " + handle.getOwner() + "." + handle.getName() + handle.getDesc());
        }

        String newOwner = methodTargets.get(key);
        if (newOwner != null) return new Handle(handle.getTag(), newOwner, handle.getName(), remapDescriptor(handle.getDesc()), targetClass != null && targetClass.isInterface());

        MethodNode helper = findMethod(sourceNode, handle.getName(), handle.getDesc());
        if (helper == null || isNotSyntheticHelper(helper)) throw new ModifyFormatException("unresolved @Extend handle: " + handle.getOwner() + "." + handle.getName() + handle.getDesc());

        addHelper(helper, sourceNode, helpers, visiting);
        return new Handle(handle.getTag(), targetOwner, handle.getName(), handle.getDesc(), targetClass != null && targetClass.isInterface());
    }

    private Object remapConstant(Object value, ClassNode sourceNode, Map<String, MethodNode> helpers, Set<String> visiting) {
        if (value instanceof Handle) return remapHandle((Handle) value, sourceNode, helpers, visiting);
        if (value instanceof Type) return remapType((Type) value);
        if (value instanceof ConstantDynamic) {
            ConstantDynamic dynamic = (ConstantDynamic) value;
            Handle handle = remapHandle(dynamic.getBootstrapMethod(), sourceNode, helpers, visiting);
            Object[] args = new Object[dynamic.getBootstrapMethodArgumentCount()];
            for (int i = 0; i < args.length; i++) args[i] = remapConstant(dynamic.getBootstrapMethodArgument(i), sourceNode, helpers, visiting);
            return new ConstantDynamic(dynamic.getName(), dynamic.getDescriptor(), handle, args);
        }
        return value;
    }

    private Type remapType(Type type) {
        if (type == null) return null;
        if (type.getSort() == Type.OBJECT && type.getInternalName().equals(sourceOwner)) return Type.getObjectType(targetOwner);
        if (type.getSort() == Type.ARRAY) return Type.getType(remapDescriptor(type.getDescriptor()));
        if (type.getSort() == Type.METHOD) return Type.getMethodType(remapDescriptor(type.getDescriptor()));
        return type;
    }

    private String remapDescriptor(String descriptor) {
        if (descriptor == null) return null;
        String sourceDescriptor = "L" + sourceOwner + ";";
        String targetDescriptor = "L" + targetOwner + ";";
        return descriptor.replace(sourceDescriptor, targetDescriptor);
    }

    private String remapGenericSignature(String signature) {
        if (signature == null) return null;
        return signature.replace("L" + sourceOwner + ";", "L" + targetOwner + ";");
    }

    private List<Object> remapFrameTypes(List<Object> types) {
        if (types == null) return null;
        List<Object> result = new ArrayList<>(types.size());
        for (Object value : types) {
            if (value instanceof String) value = remapInternalName((String) value);
            result.add(value);
        }
        return result;
    }

    private String remapInternalName(String name) {
        if (name == null) return null;
        return name.equals(sourceOwner) ? targetOwner : name;
    }

    private void remapAnnotations(List<AnnotationNode> annotations, ClassNode sourceNode, Map<String, MethodNode> helpers, Set<String> visiting) {
        if (annotations == null) return;
        for (AnnotationNode annotation : annotations) remapAnnotation(annotation, sourceNode, helpers, visiting);
    }

    private void remapParameterAnnotations(List<AnnotationNode>[] parameters, ClassNode sourceNode, Map<String, MethodNode> helpers, Set<String> visiting) {
        if (parameters == null) return;
        for (List<AnnotationNode> annotations : parameters) remapAnnotations(annotations, sourceNode, helpers, visiting);
    }

    private void remapTypeAnnotations(List<TypeAnnotationNode> annotations, ClassNode sourceNode, Map<String, MethodNode> helpers, Set<String> visiting) {
        if (annotations == null) return;
        for (TypeAnnotationNode annotation : annotations) {
            if (annotation == null || annotation.values == null) continue;
            for (int i = 1; i < annotation.values.size(); i += 2) annotation.values.set(i, remapConstant(annotation.values.get(i), sourceNode, helpers, visiting));
        }
    }

    private void remapAnnotation(AnnotationNode annotation, ClassNode sourceNode, Map<String, MethodNode> helpers, Set<String> visiting) {
        if (annotation == null || annotation.values == null) return;
        for (int i = 1; i < annotation.values.size(); i += 2) annotation.values.set(i, remapConstant(annotation.values.get(i), sourceNode, helpers, visiting));
    }

    private void addHelper(MethodNode helper, ClassNode sourceNode, Map<String, MethodNode> helpers, Set<String> visiting) {
        String key = helper.name + helper.desc;
        if (helpers.containsKey(key) || visiting.contains(key)) return;
        remapMethod(helper, sourceNode, helpers, visiting);
        helpers.put(key, helper);
    }

    private MethodNode findMethod(ClassNode node, String name, String descriptor) {
        for (MethodNode method : node.methods) if (method.name.equals(name) && method.desc.equals(descriptor)) return method;
        return null;
    }

    private boolean isNotSyntheticHelper(MethodNode method) {
        return (method.access & Opcodes.ACC_SYNTHETIC) == 0 && !method.name.startsWith(LAMBDA_PREFIX);
    }

    private void addMethodTarget(Method method) {
        if (method == null) return;
        addMethodTarget(internalName(method.getDeclaringClass()), method.getName(), DescriptorFormat.getMethodDescriptor(method));
    }

    private void addMethodTarget(String owner, String name, String descriptor) {
        if (owner == null || name == null || descriptor == null || targetOwner == null) return;
        methodTargets.put(new MemberKey(owner, name, descriptor), targetOwner);
    }

    private void addFieldTarget(java.lang.reflect.Field field) {
        if (field == null || targetOwner == null) return;
        String owner = internalName(field.getDeclaringClass());
        fieldTargets.put(new MemberKey(owner, field.getName(), DescriptorFormat.getDescriptor(field.getType())), new MemberMapping(targetOwner, field.getName()));
    }

    private void addFieldTarget(ExtendField field) {
        if (field == null || field.getField() == null || field.getTargetName() == null || targetOwner == null) return;
        java.lang.reflect.Field source = field.getField();
        String owner = internalName(source.getDeclaringClass());
        fieldTargets.put(new MemberKey(owner, source.getName(), DescriptorFormat.getDescriptor(source.getType())), new MemberMapping(targetOwner, field.getTargetName()));
    }

    private static String internalName(Class<?> type) {
        return type.getName().replace('.', '/');
    }

    private static PrintStream out() {
        PrintStream stream = InternalBootManager.getInstance().getPrintStream();
        return stream == null ? System.out : stream;
    }

    private void log(String message, Throwable throwable) {
        PrintStream stream = out();
        stream.println("[ByteOps][ExtendMethod] " + message);
        if (throwable != null) throwable.printStackTrace(stream);
    }

    private static final class MemberKey {
        private final String owner;
        private final String name;
        private final String descriptor;

        private MemberKey(String owner, String name, String descriptor) {
            this.owner = owner;
            this.name = name;
            this.descriptor = descriptor;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) return true;
            if (!(other instanceof MemberKey)) return false;
            MemberKey key = (MemberKey) other;
            return Objects.equals(owner, key.owner) && Objects.equals(name, key.name) && Objects.equals(descriptor, key.descriptor);
        }

        @Override
        public int hashCode() {
            return Objects.hash(owner, name, descriptor);
        }
    }
}