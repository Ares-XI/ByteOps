package io.byteops.internal.format.functional.inject.point;

import io.byteops.internal.format.functional.inject.InjectionSnippet;
import io.byteops.internal.format.functional.inject.codegen.InjectionEmitter;
import io.byteops.internal.format.functional.inject.codegen.MethodFrameAnalyzer;
import io.byteops.modify.util.At;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

abstract class AbstractInjectionPoint implements InjectionPoint {
    private final At at;

    protected AbstractInjectionPoint(At at) {
        this.at = at;
    }

    @Override
    public At at() {
        return at;
    }

    protected List<AbstractInsnNode> collect(MethodNode method, Predicate<AbstractInsnNode> predicate) {
        List<AbstractInsnNode> points = new ArrayList<>();
        for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (predicate.test(insn)) points.add(insn);
        }
        return points;
    }

    @Override
    public InjectionSnippet build(InjectionEmitter emitter,
                                  MethodNode targetMethod,
                                  AbstractInsnNode anchor,
                                  MethodFrameAnalyzer frames) {
        return emitter.buildStackPreserving(targetMethod, anchor, frames);
    }
}
