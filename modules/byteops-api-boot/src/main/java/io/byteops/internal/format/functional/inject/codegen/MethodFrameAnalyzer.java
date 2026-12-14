package io.byteops.internal.format.functional.inject.codegen;

import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LineNumberNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.BasicInterpreter;
import org.objectweb.asm.tree.analysis.BasicValue;
import org.objectweb.asm.tree.analysis.Frame;

public final class MethodFrameAnalyzer {
    private final InsnList instructions;
    private final Frame<BasicValue>[] frames;

    private MethodFrameAnalyzer(MethodNode method, Frame<BasicValue>[] frames) {
        this.instructions = method.instructions;
        this.frames = frames;
    }

    public static MethodFrameAnalyzer analyze(String owner, MethodNode method) throws AnalyzerException {
        Analyzer<BasicValue> analyzer = new Analyzer<BasicValue>(new BasicInterpreter());
        Frame<BasicValue>[] frames = analyzer.analyze(owner, method);
        return new MethodFrameAnalyzer(method, frames);
    }

    public Frame<BasicValue> frame(AbstractInsnNode insn) {
        int index = instructions.indexOf(insn);
        if (index < 0 || index >= frames.length) return null;
        return frames[index];
    }

    public boolean isEmpty(AbstractInsnNode insn) {
        Frame<BasicValue> frame = frame(insn);
        return frame != null && frame.getStackSize() == 0;
    }

    public AbstractInsnNode findForwardEmptyPoint(AbstractInsnNode start) {
        AbstractInsnNode current = nextExecutable(start);
        while (current != null) {
            if (isEmpty(current)) return current;
            current = nextExecutable(current);
        }
        return null;
    }

    private static AbstractInsnNode nextExecutable(AbstractInsnNode node) {
        AbstractInsnNode current = node == null ? null : node.getNext();
        while ((current instanceof LabelNode || current instanceof LineNumberNode || current instanceof FrameNode)) {
            current = current.getNext();
        }
        return current;
    }
}
