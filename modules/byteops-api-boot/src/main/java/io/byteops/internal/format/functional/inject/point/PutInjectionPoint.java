package io.byteops.internal.format.functional.inject.point;


import io.byteops.modify.util.At;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.List;

import static org.objectweb.asm.Opcodes.*;

public final class PutInjectionPoint extends AbstractInjectionPoint {
    public PutInjectionPoint() {
        super(At.PUT);
    }

    @Override
    public List<AbstractInsnNode> find(MethodNode method) {
        return collect(method, insn -> isWrite(insn.getOpcode()));
    }

    private boolean isWrite(int opcode) {
        switch (opcode) {
            case PUTFIELD:
            case PUTSTATIC:
            case ISTORE:
            case LSTORE:
            case FSTORE:
            case DSTORE:
            case ASTORE:
            case IASTORE:
            case LASTORE:
            case FASTORE:
            case DASTORE:
            case AASTORE:
            case BASTORE:
            case CASTORE:
            case SASTORE:
                return true;
            default:
                return false;
        }
    }
}
