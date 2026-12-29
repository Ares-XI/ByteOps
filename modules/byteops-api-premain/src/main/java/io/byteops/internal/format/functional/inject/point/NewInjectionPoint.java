package io.byteops.internal.format.functional.inject.point;


import io.byteops.modify.util.At;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.List;

import static org.objectweb.asm.Opcodes.ANEWARRAY;
import static org.objectweb.asm.Opcodes.MULTIANEWARRAY;
import static org.objectweb.asm.Opcodes.NEW;
import static org.objectweb.asm.Opcodes.NEWARRAY;

public final class NewInjectionPoint extends AbstractInjectionPoint {
    public NewInjectionPoint() {
        super(At.NEW);
    }

    @Override
    public List<AbstractInsnNode> find(MethodNode method) {
        return collect(method, insn -> {
            int opcode = insn.getOpcode();
            return opcode == NEW || opcode == NEWARRAY || opcode == ANEWARRAY || opcode == MULTIANEWARRAY;
        });
    }
}
