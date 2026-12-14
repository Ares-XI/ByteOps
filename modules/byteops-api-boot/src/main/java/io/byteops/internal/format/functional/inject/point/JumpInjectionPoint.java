package io.byteops.internal.format.functional.inject.point;


import io.byteops.modify.util.At;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.List;

import static org.objectweb.asm.Opcodes.*;

public final class JumpInjectionPoint extends AbstractInjectionPoint {
    public JumpInjectionPoint() {
        super(At.JUMP);
    }

    @Override
    public List<AbstractInsnNode> find(MethodNode method) {
        return collect(method, insn -> isJump(insn.getOpcode()));
    }

    private boolean isJump(int opcode) {
        switch (opcode) {
            case IFEQ:
            case IFNE:
            case IFLT:
            case IFGE:
            case IFGT:
            case IFLE:
            case IF_ICMPEQ:
            case IF_ICMPNE:
            case IF_ICMPLT:
            case IF_ICMPGE:
            case IF_ICMPGT:
            case IF_ICMPLE:
            case IF_ACMPEQ:
            case IF_ACMPNE:
            case IFNULL:
            case IFNONNULL:
            case GOTO:
            case JSR:
            case TABLESWITCH:
            case LOOKUPSWITCH:
            case MONITORENTER:
            case MONITOREXIT:
                return true;
            default:
                return false;
        }
    }
}
