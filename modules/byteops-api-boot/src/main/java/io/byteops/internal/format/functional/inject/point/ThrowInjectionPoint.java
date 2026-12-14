package io.byteops.internal.format.functional.inject.point;


import io.byteops.internal.format.functional.inject.codegen.InjectionEmitter;
import io.byteops.internal.format.functional.inject.codegen.MethodFrameAnalyzer;
import io.byteops.internal.format.functional.inject.InjectionSnippet;
import io.byteops.modify.util.At;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.List;

import static org.objectweb.asm.Opcodes.ATHROW;

public final class ThrowInjectionPoint extends AbstractInjectionPoint {
    public ThrowInjectionPoint() {
        super(At.THROW);
    }

    @Override
    public List<AbstractInsnNode> find(MethodNode method) {
        return collect(method, insn -> insn.getOpcode() == ATHROW);
    }

    @Override
    public InjectionSnippet build(InjectionEmitter emitter, MethodNode targetMethod, AbstractInsnNode anchor, MethodFrameAnalyzer frames) {
        return emitter.buildThrow(targetMethod);
    }
}
