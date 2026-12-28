package io.byteops.internal.format.functional.inject;

import io.byteops.internal.InternalBootManager;
import io.byteops.internal.asm.AnnotationData;
import io.byteops.internal.asm.ClassInfo;
import io.byteops.internal.asm.MethodInfo;
import io.byteops.internal.asm.ParameterInfo;
import io.byteops.internal.exceptions.ModifyFormatException;
import io.byteops.internal.exceptions.ModifyInternalException;
import io.byteops.internal.format.ModifyAnnotations;
import io.byteops.internal.format.data.ProvideField;
import io.byteops.internal.format.data.ProvideMethod;
import io.byteops.internal.format.functional.*;
import io.byteops.internal.format.functional.inject.point.InjectionPoint;
import io.byteops.internal.instrumentation.JarClassLoader;
import io.byteops.internal.util.MemberMapping;
import io.byteops.internal.util.visitor.InjectMethodVisitor;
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
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@ApiStatus.Internal
public final class Injector {
    private static final int SLOTS_PER_INJECTOR = 32;

    private final MethodInfo method;
    private final ClassInfo target;
    private final InjectData annotation;
    private final InjectMethodVisitor visitor;
    private final MethodNode injectorTemplate;
    private final Map<String, MemberMapping> fieldMap = new HashMap<>();
    private final Map<String, MemberMapping> methodMap = new HashMap<>();

    public Injector(MethodInfo method, ClassInfo target, ProvideField[] provideFields, ExtendField[] extendFields, ProvideMethod[] provideMethods, ExtendMethod[] extendMethods) {
        this.method = method;
        this.target = target;
        this.annotation = InjectData.parse(method);

        buildFieldMap(provideFields, extendFields);
        buildMethodMap(provideMethods, extendMethods);

        this.visitor = new InjectMethodVisitor(method == null ? null : method.owner(), target == null ? null : target.internalName(), fieldMap, methodMap);
        extractMethodInstructions();
        this.injectorTemplate = buildInjectorTemplate();
    }

    private void buildFieldMap(ProvideField[] shadowFields, ExtendField[] uniqueFields) {
        String targetName = target == null ? null : target.internalName();
        if (shadowFields != null) {
            for (ProvideField sf : shadowFields) {
                if (sf == null || sf.field() == null) continue;
                String key = sf.field().owner() + ":" + sf.field().name() + ":" + sf.field().desc();
                fieldMap.put(key, new MemberMapping(targetName, sf.field().name()));
            }
        }
        if (uniqueFields != null) {
            for (ExtendField uf : uniqueFields) {
                if (uf == null || uf.fieldInfo() == null || uf.getTargetName() == null) continue;
                String key = uf.fieldInfo().owner() + ":" + uf.fieldInfo().name() + ":" + uf.fieldInfo().desc();
                fieldMap.put(key, new MemberMapping(targetName, uf.getTargetName()));
            }
        }
    }

    private void buildMethodMap(ProvideMethod[] shadowMethods, ExtendMethod[] uniqueMethods) {
        String targetName = target == null ? null : target.internalName();
        if (shadowMethods != null) {
            for (ProvideMethod sm : shadowMethods) {
                if (sm == null || sm.method() == null) continue;
                String key = sm.method().owner() + ":" + sm.method().name() + ":" + sm.method().desc();
                methodMap.put(key, new MemberMapping(targetName, sm.method().name()));
            }
        }
        if (uniqueMethods != null) {
            for (ExtendMethod um : uniqueMethods) {
                if (um == null || um.methodInfo() == null) continue;
                String key = um.methodInfo().owner() + ":" + um.methodInfo().name() + ":" + um.methodInfo().desc();
                methodMap.put(key, new MemberMapping(targetName, um.methodInfo().name()));
            }
        }
    }

    private void extractMethodInstructions() {
        try {
            JarClassLoader loader = JarClassLoader.getInstance();
            byte[] classBytes = loader == null || method == null ? null : loader.getClassBytes(method.owner().replace('/', '.'));
            if (classBytes == null) {
                log("classBytes = null for " + (method == null ? "<null>" : method.name()));
                return;
            }

            String injectorDesc = method.desc();
            new ClassReader(classBytes).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
                    if (name.equals(method.name()) && desc.equals(injectorDesc)) return visitor;
                    return null;
                }
            }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        } catch (Throwable t) {
            log("failed to read injector method " + (method == null ? "<null>" : method.name()), t);
        }
    }

    public byte[] inject(byte[] classBytes, ClassLoader loader) {
        return InjectionEngine.apply(classBytes, Collections.singletonList(this), loader);
    }

    public PreparedInjector prepare(ClassNode classNode, int index) {
        try {
            if (annotation == null) throw new ModifyInternalException("missing @Inject on " + method);
            if (visitor.instructions == null) throw new ModifyInternalException("injector bytecode is unavailable: " + method);
            if (classNode == null || target == null) throw new ModifyInternalException("target class is unavailable for " + method);

            String expectedOwner = target.internalName();
            if (!expectedOwner.equals(classNode.name)) {
                throw new ModifyInternalException("inject target class mismatch: expected " + expectedOwner + ", got " + classNode.name);
            }

            String targetName = annotation.method();
            String targetDesc = annotation.descriptor();
            MethodNode found = findMethod(classNode, targetName, targetDesc);
            if (found == null) throw new ModifyInternalException("inject target method not found: " + targetName + targetDesc);
            if ((found.access & Opcodes.ACC_ABSTRACT) != 0 || (found.access & Opcodes.ACC_NATIVE) != 0) throw new ModifyInternalException("inject target method is abstract/native: " + targetName + targetDesc);

            boolean targetStatic = (found.access & Opcodes.ACC_STATIC) != 0;
            if (targetStatic && !method.isStatic()) throw new ModifyInternalException("@Inject method must be static for static target: " + method);
            if (!ModifyAnnotations.INJECT_RESULT.equals(method.returnDesc())) throw new ModifyInternalException("@Inject method must return InjectResult: " + method);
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
        List<ParameterInfo> parameters = method.parameters();
        int maxLocalIndex = -1;

        for (ParameterInfo parameter : parameters) {
            AnnotationData argument = parameter.annotation(ModifyAnnotations.ARG);
            AnnotationData local = parameter.annotation(ModifyAnnotations.LOCAL);
            if (argument != null && local != null) throw new ModifyInternalException("@Arg and @Local cannot be combined on " + parameter + " in " + method);
            if (argument == null && local == null) throw new ModifyInternalException("injector parameter must be annotated with @Arg or @Local: " + parameter + " in " + method);

            String declared = parameter.desc();
            if (argument != null) {
                int argumentIndex = argument.integer("value", -1);
                if (argumentIndex < 0 || argumentIndex >= targetArgs.length) throw new ModifyInternalException("@Arg(" + argumentIndex + ") out of bounds in " + target.name + target.desc);
                String expected = targetArgs[argumentIndex].getDescriptor();
                if (!expected.equals(declared)) throw new ModifyInternalException("@Arg(" + argumentIndex + ") type mismatch in " + target.name + target.desc + ": expected " + expected + ", got " + declared);
                continue;
            }

            int localIndex = local.integer("value", -1);
            if (localIndex < 0) throw new ModifyInternalException("@Local index must be non-negative: " + localIndex + " in " + method);
            maxLocalIndex = Math.max(maxLocalIndex, localIndex);
        }

        if (maxLocalIndex < 0) return -1;
        if (target.localVariables == null || target.localVariables.isEmpty()) throw new ModifyInternalException("@Local requires a LocalVariableTable in " + target.name + target.desc + "; compile the target with -g and keep the local visible at the injection point");

        List<LocalVariableNode> locals = LocalSlots.userLocals(target);
        for (ParameterInfo parameter : parameters) {
            AnnotationData local = parameter.annotation(ModifyAnnotations.LOCAL);
            if (local == null) continue;
            int localIndex = local.integer("value", -1);
            if (localIndex >= locals.size()) throw new ModifyInternalException("@Local(" + localIndex + ") out of bounds in " + target.name + target.desc + " (found " + locals.size() + " local variables)");
            String declared = parameter.desc();
            LocalVariableNode resolved = locals.get(localIndex);
            if (!resolved.desc.equals(declared)) throw new ModifyInternalException("@Local(" + localIndex + ") type mismatch in " + target.name + target.desc + ": expected " + resolved.desc + ", got " + declared);
        }
        return maxLocalIndex;
    }

    private void validateLocalScopes(MethodNode target, List<AbstractInsnNode> anchors, int[] localSlots) {
        if (localSlots.length == 0) return;
        Map<AbstractInsnNode, Integer> positions = LocalSlots.positions(target);
        for (ParameterInfo parameter : method.parameters()) {
            AnnotationData local = parameter.annotation(ModifyAnnotations.LOCAL);
            if (local == null) continue;
            int localIndex = local.integer("value", -1);
            int slot = localSlots[localIndex];
            String declared = parameter.desc();
            for (AbstractInsnNode anchor : anchors) {
                if (LocalSlots.inScope(target, slot, declared, anchor, positions)) continue;
                throw new ModifyInternalException("@Local(" + localIndex + ") is not assigned before " + annotation.at() + " point in " + target.name + target.desc + "; move the injector after the assignment or drop the @Local");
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
        if (visitor.instructions == null || method == null) return null;
        MethodNode template = new MethodNode(0, method.name(), method.desc(), null, null);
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
        if (method.isStatic() || targetStatic) access |= Opcodes.ACC_STATIC;

        MethodNode mn = new MethodNode(access, name, method.desc(), null, null);
        injectorTemplate.accept(mn);
        return mn;
    }

    public MethodInfo methodInfo() {
        return method;
    }

    public ClassInfo target() {
        return target;
    }

    public int getPriority() {
        return annotation == null ? 0 : annotation.priority();
    }

    public InjectData injectData() {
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
