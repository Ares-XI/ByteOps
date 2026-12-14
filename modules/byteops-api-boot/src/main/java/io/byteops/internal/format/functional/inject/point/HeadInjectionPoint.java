package io.byteops.internal.format.functional.inject.point;


import io.byteops.internal.format.functional.inject.codegen.InjectionEmitter;
import io.byteops.internal.format.functional.inject.codegen.MethodFrameAnalyzer;
import io.byteops.internal.format.functional.inject.InjectionSnippet;
import io.byteops.modify.util.At;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LineNumberNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.Collections;
import java.util.List;

import static org.objectweb.asm.Opcodes.INVOKESPECIAL;

public final class HeadInjectionPoint extends AbstractInjectionPoint {
    public HeadInjectionPoint() {
        super(At.HEAD);
    }

    @Override
    public List<AbstractInsnNode> find(MethodNode method) {
        AbstractInsnNode point = firstExecutable(method.instructions.getFirst());
        if (method.name.equals("<init>")) {
            for (AbstractInsnNode current = method.instructions.getFirst(); current != null; current = current.getNext()) {
                if (current instanceof MethodInsnNode) {
                    MethodInsnNode call = (MethodInsnNode) current;
                    if (call.getOpcode() == INVOKESPECIAL && call.name.equals("<init>")) {
                        point = firstExecutable(call.getNext());
                        break;
                    }
                }
            }
        }
        return point == null ? Collections.emptyList() : Collections.singletonList(point);
    }

    @Override
    public InjectionSnippet build(InjectionEmitter emitter, MethodNode targetMethod, AbstractInsnNode anchor, MethodFrameAnalyzer frames) {
        return emitter.buildSimple(targetMethod);
    }

    private AbstractInsnNode firstExecutable(AbstractInsnNode node) {
        while ((node instanceof LabelNode || node instanceof LineNumberNode || node instanceof FrameNode)) node = node.getNext();
        return node;
    }
}
