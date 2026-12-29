package io.byteops.internal.format.functional.inject.point;

import io.byteops.internal.format.functional.inject.InjectionSnippet;
import io.byteops.internal.format.functional.inject.codegen.InjectionEmitter;
import io.byteops.internal.format.functional.inject.codegen.MethodFrameAnalyzer;
import io.byteops.modify.util.At;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.List;

public interface InjectionPoint {
    At at();

    List<AbstractInsnNode> find(MethodNode method);

    InjectionSnippet build(InjectionEmitter emitter, MethodNode targetMethod, AbstractInsnNode anchor, MethodFrameAnalyzer frames);
}
