package io.byteops.internal.format.functional.inject;

import io.byteops.internal.InternalBootManager;
import io.byteops.internal.exceptions.ModifyFormatException;
import io.byteops.internal.exceptions.ModifyInternalException;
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
import io.byteops.modify.util.InjectResult;
import io.byteops.modify.util.MethodReference;
import org.jetbrains.annotations.ApiStatus;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.LocalVariableNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.PrintStream;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Parameter;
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
    private final MethodNode injectorTemplate;
    private final Map<String, MemberMapping> fieldMap = new HashMap<>();
    private final Map<String, MemberMapping> methodMap = new HashMap<>();


    public Injector(Method method, Class<?> targetClass, ProvideField[] provideFields, ExtendField[] extendFields, ProvideMethod[] provideMethods, ExtendMethod[] extendMethods) {
        this.method = method;
        this.targetClass = targetClass;
        this.annotation = method.getAnnotation(Inject.class);

        buildFieldMap(provideFields, extendFields);
        buildMethodMap(provideMethods, extendMethods);

        this.visitor = new InjectMethodVisitor(method, targetClass, fieldMap, methodMap);
        extractMethodInstructions();
        this.injectorTemplate = buildInjectorTemplate();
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

    public byte[] inject(byte[] classBytes) {
        return inject(classBytes, targetClass == null ? null : targetClass.getClassLoader());
    }

    public byte[] inject(byte[] classBytes, ClassLoader loader) {
        return InjectionEngine.apply(classBytes, Collections.singletonList(this), loader);
    }

    public PreparedInjector prepare(ClassNode classNode, int index) {
        try {
            if (annotation == null) throw new ModifyInternalException("missing @Inject on " + method);
            if (visitor.instructions == null) throw new ModifyInternalException("injector bytecode is unavailable: " + method);
            if (classNode == null || targetClass == null) throw new ModifyInternalException("target class is unavailable for " + method);

            String expectedOwner = targetClass.getName().replace('.', '/');
            if (!expectedOwner.equals(classNode.name)) {
                throw new ModifyInternalException("inject target class mismatch: expected " + expectedOwner + ", got " + classNode.name);
            }

            MethodReference targetSig = annotation.method();
            String targetDesc = DescriptorFormat.getMethodDescriptor(targetSig);
            MethodNode found = findMethod(classNode, targetSig.method(), targetDesc);
            if (found == null) throw new ModifyInternalException("inject target method not found: " + targetSig.method() + targetDesc);
            if ((found.access & Opcodes.ACC_ABSTRACT) != 0 || (found.access & Opcodes.ACC_NATIVE) != 0) throw new ModifyInternalException("inject target method is abstract/native: " + targetSig.method() + targetDesc);

            boolean targetStatic = (found.access & Opcodes.ACC_STATIC) != 0;
            if (targetStatic && !Modifier.isStatic(method.getModifiers())) throw new ModifyInternalException("@Inject method must be static for static target: " + method);
            if (!InjectResult.class.isAssignableFrom(method.getReturnType())) throw new ModifyInternalException("@Inject method must return InjectResult: " + method);
            int maxLocalIndex = validateSignature(found);

            InjectionPoint strategy = InjectionPointFactory.create(annotation.at());
            List<AbstractInsnNode> allPoints = strategy.find(found);
            List<AbstractInsnNode> selected = selectPoints(allPoints, annotation.index());
            if (selected.isEmpty()) {
                int available = allPoints == null ? 0 : allPoints.size();
                log("no injection point for " + method + " at " + annotation.at() + " in " + found.name + found.desc + " (index " + annotation.index() + ", found " + available + ")");
                return null;
            }

            int[] localSlots = LocalSlots.slots(found, maxLocalIndex);
            validateLocalScopes(found, selected, localSlots);

            int baseSlot = found.maxLocals + index * SLOTS_PER_INJECTOR;
            return new PreparedInjector(this, found, selected, strategy, baseSlot, localSlots);
        } catch (ModifyInternalException | ModifyFormatException e) {
            log(e.getMessage());
            return null;
        } catch (Throwable t) {
            log("failed to prepare injector " + method, t);
            return null;
        }
    }

    private int validateSignature(MethodNode target) {
        Type[] targetArgs = Type.getArgumentTypes(target.desc);
        Parameter[] parameters = method.getParameters();
        int maxLocalIndex = -1;

        for (Parameter parameter : parameters) {
            Arg argument = parameter.getAnnotation(Arg.class);
            Local local = parameter.getAnnotation(Local.class);
            if (argument != null && local != null) throw new ModifyInternalException("@Arg and @Local cannot be combined on " + parameter + " in " + method);
            if (argument == null && local == null) throw new ModifyInternalException("injector parameter must be annotated with @Arg or @Local: " + parameter + " in " + method);

            String declared = DescriptorFormat.getDescriptor(parameter.getType());
            if (argument != null) {
                int argumentIndex = argument.value();
                if (argumentIndex < 0 || argumentIndex >= targetArgs.length) throw new ModifyInternalException("@Arg(" + argumentIndex + ") out of bounds in " + target.name + target.desc);
                String expected = targetArgs[argumentIndex].getDescriptor();
                if (!expected.equals(declared)) throw new ModifyInternalException("@Arg(" + argumentIndex + ") type mismatch in " + target.name + target.desc + ": expected " + expected + ", got " + declared);
                continue;
            }

            if (local.value() < 0) throw new ModifyInternalException("@Local index must be non-negative: " + local.value() + " in " + method);
            maxLocalIndex = Math.max(maxLocalIndex, local.value());
        }

        if (maxLocalIndex < 0) return -1;
        if (target.localVariables == null || target.localVariables.isEmpty()) throw new ModifyInternalException("@Local requires a LocalVariableTable in " + target.name + target.desc + "; compile the target with -g and keep the local visible at the injection point");

        List<LocalVariableNode> locals = LocalSlots.userLocals(target);
        for (Parameter parameter : parameters) {
            Local local = parameter.getAnnotation(Local.class);
            if (local == null) continue;
            int localIndex = local.value();
            if (localIndex >= locals.size()) throw new ModifyInternalException("@Local(" + localIndex + ") out of bounds in " + target.name + target.desc + " (found " + locals.size() + " local variables)");
            String declared = DescriptorFormat.getDescriptor(parameter.getType());
            LocalVariableNode resolved = locals.get(localIndex);
            if (!resolved.desc.equals(declared)) throw new ModifyInternalException("@Local(" + localIndex + ") type mismatch in " + target.name + target.desc + ": expected " + resolved.desc + ", got " + declared);
        }
        return maxLocalIndex;
    }

    private void validateLocalScopes(MethodNode target, List<AbstractInsnNode> anchors, int[] localSlots) {
        if (localSlots.length == 0) return;
        Map<AbstractInsnNode, Integer> positions = LocalSlots.positions(target);
        for (Parameter parameter : method.getParameters()) {
            Local local = parameter.getAnnotation(Local.class);
            if (local == null) continue;
            int slot = localSlots[local.value()];
            String declared = DescriptorFormat.getDescriptor(parameter.getType());
            for (AbstractInsnNode anchor : anchors) {
                if (LocalSlots.inScope(target, slot, declared, anchor, positions)) continue;
                throw new ModifyInternalException("@Local(" + local.value() + ") is not assigned before " + annotation.at() + " point in " + target.name + target.desc + "; move the injector after the assignment or drop the @Local");
            }
        }
    }

    private List<AbstractInsnNode> selectPoints(List<AbstractInsnNode> allPoints, int index) {
        if (allPoints == null || allPoints.isEmpty()) return Collections.emptyList();
        if (index == -1) return allPoints;
        if (index < 0 || index >= allPoints.size()) return Collections.emptyList();
        return Collections.singletonList(allPoints.get(index));
    }

    private MethodNode findMethod(ClassNode classNode, String name, String descriptor) {
        for (MethodNode candidate : classNode.methods) if (candidate.name.equals(name) && candidate.desc.equals(descriptor)) return candidate;
        return null;
    }

    private MethodNode buildInjectorTemplate() {
        if (visitor.instructions == null) return null;
        MethodNode template = new MethodNode(0, method.getName(), DescriptorFormat.getMethodDescriptor(method), null, null);
        template.instructions.add(visitor.instructions);
        template.tryCatchBlocks.addAll(visitor.tryCatchBlocks);
        template.localVariables.addAll(visitor.localVariables);
        template.maxLocals = visitor.maxLocals;
        template.maxStack = visitor.maxStack;
        return template;
    }

    MethodNode createInjectorMethodNode(String name, boolean targetStatic) {
        if (injectorTemplate == null) {
            log("cannot create injector method, bytecode is unavailable: " + method);
            return null;
        }
        int access = Opcodes.ACC_PRIVATE | Opcodes.ACC_SYNTHETIC;
        if (Modifier.isStatic(method.getModifiers()) || targetStatic) access |= Opcodes.ACC_STATIC;

        MethodNode mn = new MethodNode(access, name, DescriptorFormat.getMethodDescriptor(method), null, null);
        injectorTemplate.accept(mn);
        return mn;
    }

    public Method getMethod() {
        return method;
    }

    public Class<?> getTargetClass() {
        return targetClass;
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
