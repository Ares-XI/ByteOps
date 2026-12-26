package io.byteops.internal.format.functional.inject.codegen;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.objectweb.asm.Opcodes.ACC_PUBLIC;
import static org.objectweb.asm.Opcodes.ACC_STATIC;
import static org.objectweb.asm.Opcodes.IADD;
import static org.objectweb.asm.Opcodes.ILOAD;
import static org.objectweb.asm.Opcodes.IRETURN;
import static org.objectweb.asm.Opcodes.NOP;

class MethodFrameAnalyzerTest {

    /**
     * Injectors share one analyzer instance per target method, but they insert code
     * while the remaining injectors are still being emitted. Frame lookup must not
     * depend on the current position of an instruction inside the live InsnList.
     */
    @Test
    void frameOfInstructionSurvivesInsertionsBeforeIt() throws Exception {
        MethodNode method = new MethodNode(ACC_PUBLIC | ACC_STATIC, "add", "(II)I", null, null);
        method.maxLocals = 2;
        method.maxStack = 2;

        VarInsnNode firstLoad = new VarInsnNode(ILOAD, 0);
        VarInsnNode secondLoad = new VarInsnNode(ILOAD, 1);
        InsnNode add = new InsnNode(IADD);
        method.instructions.add(firstLoad);
        method.instructions.add(secondLoad);
        method.instructions.add(add);
        method.instructions.add(new InsnNode(IRETURN));

        MethodFrameAnalyzer analyzer = MethodFrameAnalyzer.analyze("test/Add", method);
        assertNotNull(analyzer.frame(add));
        assertEquals(2, analyzer.frame(add).getStackSize());
        assertEquals(1, analyzer.frame(secondLoad).getStackSize());

        InsnNode nop = new InsnNode(NOP);
        InsnList inserted = new InsnList();
        inserted.add(nop);
        inserted.add(new InsnNode(NOP));
        method.instructions.insertBefore(firstLoad, inserted);

        assertNotNull(analyzer.frame(add), "frame of a known instruction must stay available after insertions");
        assertEquals(2, analyzer.frame(add).getStackSize(), "frame of a known instruction must not shift");
        assertEquals(1, analyzer.frame(secondLoad).getStackSize());
        assertNull(analyzer.frame(nop), "inserted instructions have no analyzed frame");
    }
}