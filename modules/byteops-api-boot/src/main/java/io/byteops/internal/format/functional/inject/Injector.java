package io.byteops.internal.format.functional.inject;

import io.byteops.internal.InternalBootManager;
import io.byteops.internal.exceptions.ModifyInternalException;
import io.byteops.internal.format.data.ArgumentParameter;
import io.byteops.internal.format.data.LocalParameter;
import io.byteops.internal.format.data.ProvideField;
import io.byteops.internal.format.data.ProvideMethod;
import io.byteops.internal.format.functional.*;
import io.byteops.internal.format.functional.inject.point.InjectionPoint;
import io.byteops.internal.instrumentation.JarClassLoader;
import io.byteops.internal.util.DescriptorFormat;
import io.byteops.internal.util.MemberMapping;
import io.byteops.internal.util.visitor.InjectMethodVisitor;
import io.byteops.modify.Arg;
import io.byteops.modify.Inject;
import io.byteops.modify.Local;
import io.byteops.modify.util.At;
import io.byteops.modify.util.InjectResult;
import io.byteops.modify.util.MethodReference;
import org.jetbrains.annotations.ApiStatus;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.PrintStream;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@ApiStatus.Internal
public final class Injector {
    private static final int SLOTS_PER_INJECTOR = 32;

    private final Method method;
    private final Class<?> targetClass;
    private final Inject annotation;
    private final InjectMethodVisitor visitor;
    private final Map<String, MemberMapping> fieldMap = new HashMap<>();
    private final Map<String, MemberMapping> methodMap = new HashMap<>();
    private final ArgumentParameter[] argumentParams;
    private final LocalParameter[] localParameters;

    private int injectorIndex;
    private int originalMaxLocals;
    private MethodNode targetMethod;
    private List<AbstractInsnNode> points = Collections.emptyList();
    private InjectionPoint pointStrategy;

    public Injector(java.lang.reflect.Method method, Class<?> targetClass, ProvideField[] provideFields, ExtendField[] extendFields, ProvideMethod[] provideMethods, ExtendMethod[] extendMethods, ArgumentParameter[] argumentParams, LocalParameter[] localParameters) {
        this.method = method;
        this.targetClass = targetClass;
        this.annotation = method.getAnnotation(Inject.class);
        this.argumentParams = argumentParams == null ? new ArgumentParameter[0] : argumentParams;
        this.localParameters = localParameters == null ? new LocalParameter[0] : localParameters;

        buildFieldMap(provideFields, extendFields);
        buildMethodMap(provideMethods, extendMethods);

        this.visitor = new InjectMethodVisitor(method, targetClass, fieldMap, methodMap);
        extractMethodInstructions();
    }

    private void buildFieldMap(ProvideField[] shadowFields, ExtendField[] uniqueFields) {
        String targetName = targetClass.getName().replace('.', '/');
        if (shadowFields != null) {
            for (ProvideField sf : shadowFields) {
                String owner = sf.field().getDeclaringClass().getName().replace('.', '/');
                String key = owner + ":" + sf.field().getName() + ":" + DescriptorFormat.getDescriptor(sf.field().getType());
                fieldMap.put(key, new MemberMapping(targetName, sf.field().getName()));
            }
        }
        if (uniqueFields != null) {
            for (ExtendField uf : uniqueFields) {
                if (uf == null || uf.getField() == null || uf.getTargetName() == null) continue;
                String owner = uf.getField().getDeclaringClass().getName().replace('.', '/');
                String key = owner + ":" + uf.getField().getName() + ":" + DescriptorFormat.getDescriptor(uf.getField().getType());
                fieldMap.put(key, new MemberMapping(targetName, uf.getTargetName()));
            }
        }
    }

    private void buildMethodMap(ProvideMethod[] shadowMethods, ExtendMethod[] uniqueMethods) {
        String targetName = targetClass.getName().replace('.', '/');
        if (shadowMethods != null) {
            for (ProvideMethod sm : shadowMethods) {
                String owner = sm.method().getDeclaringClass().getName().replace('.', '/');
                String key = owner + ":" + sm.method().getName() + ":" + DescriptorFormat.getMethodDescriptor(sm.method());
                methodMap.put(key, new MemberMapping(targetName, sm.method().getName()));
            }
        }
        if (uniqueMethods != null) {
            for (ExtendMethod um : uniqueMethods) {
                if (um == null || um.getMethod() == null) continue;
                String owner = um.getMethod().getDeclaringClass().getName().replace('.', '/');
                String key = owner + ":" + um.getMethod().getName() + ":" + DescriptorFormat.getMethodDescriptor(um.getMethod());
                methodMap.put(key, new MemberMapping(targetName, um.getMethod().getName()));
            }
        }
    }

    private void extractMethodInstructions() {
        try {
            JarClassLoader loader = JarClassLoader.getInstance();
            byte[] classBytes = loader == null ? null : loader.getClassBytes(method.getDeclaringClass().getName());
            if (classBytes == null) {
                log("classBytes = null for " + method.getName());
                return;
            }

            String injectorDesc = DescriptorFormat.getMethodDescriptor(method);
            new ClassReader(classBytes).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
                    if (name.equals(method.getName()) && desc.equals(injectorDesc)) return visitor;
                    return null;
                }
            }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        } catch (Throwable t) {
            log("failed to read injector method " + method.getName(), t);
        }
    }

//    public boolean preparing(byte[] classBytes, int index) {
//        try {
//            ClassNode classNode = new ClassNode();
//            new ClassReader(classBytes).accept(classNode, ClassReader.SKIP_FRAMES);
//            return prepare(classNode, index);
//        } catch (Throwable t) {
//            log("failed to prepare injector " + method, t);
//            return false;
//        }
//    }

    public byte[] inject(byte[] classBytes) {
        return inject(classBytes, targetClass == null ? null : targetClass.getClassLoader());
    }

    public byte[] inject(byte[] classBytes, ClassLoader loader) {
        return InjectionEngine.apply(classBytes, Collections.singletonList(this), loader);
    }

    public boolean prepare(ClassNode classNode, int index) {
        try {
            if (annotation == null) throw new ModifyInternalException("missing @Inject on " + method);
            if (visitor.instructions == null) throw new ModifyInternalException("injector bytecode is unavailable: " + method);
            if (classNode == null || targetClass == null) throw new ModifyInternalException("target class is unavailable for " + method);

            String expectedOwner = targetClass.getName().replace('.', '/');
            if (!expectedOwner.equals(classNode.name)) {
                throw new ModifyInternalException("inject target class mismatch: expected " + expectedOwner + ", got " + classNode.name);
            }

            this.injectorIndex = index;
            MethodReference targetSig = annotation.method();
            String targetDesc = DescriptorFormat.getMethodDescriptor(targetSig);
            MethodNode found = findMethod(classNode, targetSig.method(), targetDesc);
            if (found == null) throw new ModifyInternalException("inject target method not found: " + targetSig.method() + targetDesc);
            if ((found.access & Opcodes.ACC_ABSTRACT) != 0 || (found.access & Opcodes.ACC_NATIVE) != 0) {
                throw new ModifyInternalException("inject target method is abstract/native: " + targetSig.method() + targetDesc);
            }

            boolean targetStatic = (found.access & Opcodes.ACC_STATIC) != 0;
            if (targetStatic && !Modifier.isStatic(method.getModifiers())) {
                throw new ModifyInternalException("@Inject method must be static for static target: " + method);
            }
            if (!InjectResult.class.isAssignableFrom(method.getReturnType())) {
                throw new ModifyInternalException("@Inject method must return InjectResult: " + method);
            }
            validateArguments(found);

            this.targetMethod = found;
            this.originalMaxLocals = found.maxLocals;
            this.pointStrategy = InjectionPointFactory.create(annotation.at());
            this.points = selectPoints(pointStrategy.find(found), annotation.index());
            return !points.isEmpty();
        } catch (Throwable t) {
            log("failed to prepare injector " + method, t);
            return false;
        }
    }

    private void validateArguments(MethodNode target) {
        if (argumentParams != null) {
            int targetArgs = org.objectweb.asm.Type.getArgumentTypes(target.desc).length;
            for (ArgumentParameter ap : argumentParams) {
                int index = ap.parameter().getAnnotation(Arg.class).value();
                if (index < 0 || index >= targetArgs) {
                    throw new ModifyInternalException("@Arg(" + index + ") out of bounds in " + target.name);
                }
            }
        }
        if (localParameters != null) {
            for (LocalParameter lp : localParameters) {
                int index = lp.parameter().getAnnotation(Local.class).value();
                if (index < 0) throw new ModifyInternalException("@Local index must be non-negative: " + index);
            }
        }
    }

    private List<AbstractInsnNode> selectPoints(List<AbstractInsnNode> allPoints, int index) {
        if (allPoints == null || allPoints.isEmpty()) return Collections.emptyList();
        if (index == -1) return allPoints;
        if (index < 0 || index >= allPoints.size()) {
            log("index out of bounds: " + index + " (found " + allPoints.size() + ")");
            return Collections.emptyList();
        }
        return Collections.singletonList(allPoints.get(index));
    }

    private MethodNode findMethod(ClassNode classNode, String name, String descriptor) {
        for (MethodNode candidate : classNode.methods) {
            if (candidate.name.equals(name) && candidate.desc.equals(descriptor)) return candidate;
        }
        return null;
    }

    MethodNode createInjectorMethodNode(String name, boolean targetStatic) {
        if (visitor.instructions == null) {
            log("cannot create injector method, bytecode is unavailable: " + method);
            return null;
        }
        int access = Opcodes.ACC_PRIVATE | Opcodes.ACC_SYNTHETIC;
        if (Modifier.isStatic(method.getModifiers()) || targetStatic) access |= Opcodes.ACC_STATIC;

        MethodNode mn = new MethodNode(access, name, DescriptorFormat.getMethodDescriptor(method), null, null);
        visitor.instructions.forEach(mn.instructions::add);
        mn.tryCatchBlocks.addAll(visitor.tryCatchBlocks);
        mn.localVariables.addAll(visitor.localVariables);
        mn.maxLocals = visitor.maxLocals;
        mn.maxStack = visitor.maxStack;
        return mn;
    }

    int getBaseSlot() {
        return originalMaxLocals + injectorIndex * SLOTS_PER_INJECTOR;
    }

    String getTargetKey() {
        return targetMethod == null ? "" : targetMethod.name + ":" + targetMethod.desc;
    }

    MethodNode getTargetMethod() {
        return targetMethod;
    }

    List<AbstractInsnNode> getPoints() {
        return points;
    }

    InjectionPoint getPointStrategy() {
        return pointStrategy;
    }

    At getAt() {
        return annotation.at();
    }

    public Method getMethod() {
        return method;
    }

    public Class<?> getTargetClass() {
        return targetClass;
    }

    public ArgumentParameter[] getArgumentParameters() {
        return argumentParams;
    }

    public LocalParameter[] getLocalParameters() {
        return localParameters;
    }

    public int getPriority() {
        return annotation.priority();
    }

    public Inject getAnnotation() {
        return annotation;
    }

    private void log(String message) {
        log(message, null);
    }

    private void log(String message, Throwable throwable) {
        PrintStream stream = InternalBootManager.getInstance().getPrintStream();
        if (stream == null) stream = System.out;
        stream.println("[ByteOps][Injector] " + message);
        if (throwable != null) throwable.printStackTrace(stream);
    }
}
