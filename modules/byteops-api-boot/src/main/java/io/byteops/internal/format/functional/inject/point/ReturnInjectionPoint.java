package io.byteops.internal.format.functional.inject.point;


import io.byteops.internal.format.functional.inject.codegen.InjectionEmitter;
import io.byteops.internal.format.functional.inject.codegen.MethodFrameAnalyzer;
import io.byteops.internal.format.functional.inject.InjectionSnippet;
import io.byteops.modify.util.At;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.List;

import static org.objectweb.asm.Opcodes.ARETURN;
import static org.objectweb.asm.Opcodes.DRETURN;
import static org.objectweb.asm.Opcodes.FRETURN;
import static org.objectweb.asm.Opcodes.IRETURN;
import static org.objectweb.asm.Opcodes.LRETURN;
import static org.objectweb.asm.Opcodes.RETURN;

public final class ReturnInjectionPoint extends AbstractInjectionPoint {
    public ReturnInjectionPoint() {
        super(At.RETURN);
    }

    @Override
    public List<AbstractInsnNode> find(MethodNode method) {
        return collect(method, insn -> {
            int opcode = insn.getOpcode();
            return opcode == RETURN || opcode == ARETURN || opcode == IRETURN || opcode == LRETURN || opcode == FRETURN || opcode == DRETURN;
        });
    }

    @Override
    public InjectionSnippet build(InjectionEmitter emitter, MethodNode targetMethod, AbstractInsnNode anchor, MethodFrameAnalyzer frames) {
        return emitter.buildReturn(targetMethod);
    }
}
