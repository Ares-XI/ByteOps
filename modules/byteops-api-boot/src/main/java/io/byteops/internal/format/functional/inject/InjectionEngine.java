package io.byteops.internal.format.functional.inject;

import io.byteops.internal.InternalBootManager;
import io.byteops.internal.format.functional.inject.codegen.InjectionEmitter;
import io.byteops.internal.format.functional.inject.codegen.MethodFrameAnalyzer;
import io.byteops.internal.util.DescriptorFormat;
import io.byteops.modify.util.MethodReference;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.analysis.BasicValue;
import org.objectweb.asm.tree.analysis.Frame;

import java.io.PrintStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.objectweb.asm.Opcodes.ACC_STATIC;

public final class InjectionEngine {
    private InjectionEngine() {
    }

    public static byte[] apply(byte[] classBytes, List<Injector> injectors, ClassLoader loader) {
        if (classBytes == null || injectors == null || injectors.isEmpty()) return classBytes;
        try {
            ClassNode classNode = new ClassNode();
            new ClassReader(classBytes).accept(classNode, ClassReader.SKIP_FRAMES);

            List<Injector> prepared = new ArrayList<>();
            Map<String, Integer> counts = new HashMap<>();
            for (Injector injector : injectors) {
                String key = injectorKey(injector);
                int index = counts.getOrDefault(key, 0);
                if (!injector.prepare(classNode, index)) continue;
                prepared.add(injector);
                counts.put(key, index + 1);
            }
            if (prepared.isEmpty()) return classBytes;

            Map<String, List<Injector>> byMethod = new LinkedHashMap<>();
            for (Injector injector : prepared) {
                String key = injector.getTargetKey();
                List<Injector> group = byMethod.computeIfAbsent(key, k -> new ArrayList<>());
                group.add(injector);
            }

            for (List<Injector> group : byMethod.values()) applyGroup(classNode, group);
            stripFrames(classNode);
            ClassWriter writer = new SafeClassWriter(ClassWriter.COMPUTE_MAXS | ClassWriter.COMPUTE_FRAMES, loader);
            classNode.accept(writer);
            return writer.toByteArray();
        } catch (Throwable t) {
            log("failed to apply injectors", t);
            return classBytes;
        }
    }

    private static void applyGroup(ClassNode classNode, List<Injector> group) {
        if (group == null || group.isEmpty()) return;
        MethodNode targetMethod = group.get(0).getTargetMethod();
        if (targetMethod == null) return;

        MethodFrameAnalyzer frames;
        try {
            frames = MethodFrameAnalyzer.analyze(classNode.name, targetMethod);
        } catch (Throwable t) {
            log("failed to analyze target method " + targetMethod.name + targetMethod.desc, t);
            return;
        }

        Map<Injector, String> injectorNames = new HashMap<>();
        boolean targetStatic = (targetMethod.access & ACC_STATIC) != 0;
        for (Injector injector : group) {
            String name = "injector$" + UUID.randomUUID().toString().replace("-", "");
            MethodNode injectorMethod = injector.createInjectorMethodNode(name, targetStatic);
            if (injectorMethod == null) continue;
            classNode.methods.add(injectorMethod);
            injectorNames.put(injector, name);
        }

        Map<AbstractInsnNode, List<Injector>> anchors = new LinkedHashMap<>();
        for (Injector injector : group) {
            if (!injectorNames.containsKey(injector)) continue;
            for (AbstractInsnNode point : injector.getPoints()) {
                if (point == null) continue;
                AbstractInsnNode resolved = resolvePoint(point, frames);
                List<Injector> atPoint = anchors.computeIfAbsent(resolved, k -> new ArrayList<>());
                atPoint.add(injector);
            }
        }

        for (Map.Entry<AbstractInsnNode, List<Injector>> entry : anchors.entrySet()) {
            List<Injector> atPoint = entry.getValue();
            atPoint.sort(new Comparator<Injector>() {
                @Override
                public int compare(Injector left, Injector right) {
                    return Integer.compare(right.getPriority(), left.getPriority());
                }
            });

            InsnList combined = new InsnList();
            for (Injector injector : atPoint) {
                InjectionEmitter emitter = new InjectionEmitter(injector, injectorNames.get(injector), injector.getBaseSlot());
                InjectionSnippet snippet = injector.getPointStrategy().build(emitter, targetMethod, entry.getKey(), frames);
                if (snippet == null) {
                    log("skipping injector " + injector.getMethod() + " at " + entry.getKey(), null);
                    continue;
                }
                combined.add(snippet.instructions);
                if (snippet.tryCatchBlock != null) targetMethod.tryCatchBlocks.add(snippet.tryCatchBlock);
            }
            if (combined.size() > 0) targetMethod.instructions.insertBefore(entry.getKey(), combined);
        }
    }

    private static AbstractInsnNode resolvePoint(AbstractInsnNode point, MethodFrameAnalyzer frames) {
        Frame<BasicValue> frame = frames.frame(point);
        if (frame == null) return point;

        for (int i = 0; i < frame.getStackSize(); i++) {
            BasicValue value = frame.getStack(i);
            if (value == null || value.getType() == null) {
                AbstractInsnNode safe = frames.findForwardEmptyPoint(point);
                if (safe != null) return safe;
                break;
            }
        }
        return point;
    }

    private static String injectorKey(Injector injector) {
        MethodReference reference = injector.getAnnotation().method();
        return reference.method() + ":" + DescriptorFormat.getMethodDescriptor(reference);
    }

    private static void stripFrames(ClassNode classNode) {
        for (MethodNode method : classNode.methods) {
            Iterator<AbstractInsnNode> iterator = method.instructions.iterator();
            while (iterator.hasNext()) {
                if (iterator.next() instanceof FrameNode) iterator.remove();
            }
        }
    }

    private static void log(String message, Throwable throwable) {
        PrintStream stream = InternalBootManager.getInstance().getPrintStream();
        if (stream == null) stream = System.out;
        stream.println("[ByteOps][InjectionEngine] " + message);
        if (throwable != null) throwable.printStackTrace(stream);
    }
}
