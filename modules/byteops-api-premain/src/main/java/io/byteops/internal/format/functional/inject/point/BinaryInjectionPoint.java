package io.byteops.internal.format.functional.inject.point;


import io.byteops.modify.util.At;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.List;

import static org.objectweb.asm.Opcodes.*;

public final class BinaryInjectionPoint extends AbstractInjectionPoint {
    public BinaryInjectionPoint() {
        super(At.BINARY);
    }

    @Override
    public List<AbstractInsnNode> find(MethodNode method) {
        return collect(method, insn -> isBinary(insn.getOpcode()));
    }

    private boolean isBinary(int opcode) {
        switch (opcode) {
            case IADD:
            case ISUB:
            case IMUL:
            case IDIV:
            case IREM:
            case INEG:
            case LADD:
            case LSUB:
            case LMUL:
            case LDIV:
            case LREM:
            case LNEG:
            case FADD:
            case FSUB:
            case FMUL:
            case FDIV:
            case FREM:
            case FNEG:
            case DADD:
            case DSUB:
            case DMUL:
            case DDIV:
            case DREM:
            case DNEG:
            case ISHL:
            case ISHR:
            case IUSHR:
            case LSHL:
            case LSHR:
            case LUSHR:
            case IAND:
            case IOR:
            case IXOR:
            case LAND:
            case LOR:
            case LXOR:
            case I2L:
            case I2F:
            case I2D:
            case L2I:
            case L2F:
            case L2D:
            case F2I:
            case F2L:
            case F2D:
            case D2I:
            case D2L:
            case D2F:
            case I2B:
            case I2C:
            case I2S:
            case LCMP:
            case FCMPL:
            case FCMPG:
            case DCMPL:
            case DCMPG:
            case CHECKCAST:
            case INSTANCEOF:
                return true;
            default:
                return false;
        }
    }
}
