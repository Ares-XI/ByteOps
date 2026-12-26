package io.byteops.internal.format.functional.inject.codegen;

import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LineNumberNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.BasicInterpreter;
import org.objectweb.asm.tree.analysis.BasicValue;
import org.objectweb.asm.tree.analysis.Frame;

import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Frames of a target method, bound to instruction identities.
 *
 * The analyzed instruction list is mutated while injectors are emitted, therefore a frame
 * must never be looked up by the current position of an instruction inside the list:
 * inserting injector code shifts every later index and yields a frame of another
 * instruction (or no frame at all), which silently drops or corrupts other injectors.
 */
public final class MethodFrameAnalyzer {
    private final Map<AbstractInsnNode, Frame<BasicValue>> frames;

    private MethodFrameAnalyzer(MethodNode method, Frame<BasicValue>[] frames) {
        this.frames = new IdentityHashMap<AbstractInsnNode, Frame<BasicValue>>();
        AbstractInsnNode insn = method.instructions.getFirst();
        for (int index = 0; insn != null; index++, insn = insn.getNext()) {
            if (index < frames.length) this.frames.put(insn, frames[index]);
        }
    }

    public static MethodFrameAnalyzer analyze(String owner, MethodNode method) throws AnalyzerException {
        Analyzer<BasicValue> analyzer = new Analyzer<BasicValue>(new BasicInterpreter());
        Frame<BasicValue>[] frames = analyzer.analyze(owner, method);
        return new MethodFrameAnalyzer(method, frames);
    }

    public Frame<BasicValue> frame(AbstractInsnNode insn) {
        return insn == null ? null : frames.get(insn);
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