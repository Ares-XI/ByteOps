package io.byteops.internal.format.functional.inject.point;


import io.byteops.modify.util.At;
import org.objectweb.asm.tree.MethodNode;

import java.util.List;

import static org.objectweb.asm.Opcodes.INVOKEDYNAMIC;
import static org.objectweb.asm.Opcodes.INVOKEINTERFACE;
import static org.objectweb.asm.Opcodes.INVOKESPECIAL;
import static org.objectweb.asm.Opcodes.INVOKESTATIC;
import static org.objectweb.asm.Opcodes.INVOKEVIRTUAL;

public final class InvokeInjectionPoint extends AbstractInjectionPoint {
    public InvokeInjectionPoint() {
        super(At.INVOKE);
    }

    @Override
    public List<org.objectweb.asm.tree.AbstractInsnNode> find(MethodNode method) {
        return collect(method, insn -> {
            int opcode = insn.getOpcode();
            return opcode == INVOKEVIRTUAL || opcode == INVOKESTATIC || opcode == INVOKESPECIAL || opcode == INVOKEINTERFACE || opcode == INVOKEDYNAMIC;
        });
    }
}
