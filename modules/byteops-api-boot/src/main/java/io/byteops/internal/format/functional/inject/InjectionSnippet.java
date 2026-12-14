package io.byteops.internal.format.functional.inject;

import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.TryCatchBlockNode;

public final class InjectionSnippet {
    final InsnList instructions;
    final TryCatchBlockNode tryCatchBlock;

    public InjectionSnippet(InsnList instructions, TryCatchBlockNode tryCatchBlock) {
        this.instructions = instructions;
        this.tryCatchBlock = tryCatchBlock;
    }
}
