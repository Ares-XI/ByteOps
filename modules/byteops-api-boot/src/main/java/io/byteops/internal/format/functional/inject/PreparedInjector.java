package io.byteops.internal.format.functional.inject;

import io.byteops.internal.format.functional.inject.point.InjectionPoint;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.List;

/**
 * Immutable per-application plan. A cached Injector instance is shared between
 * target classes; its per-target state must not live in the Injector itself.
 */
final class PreparedInjector {
    final Injector injector;
    final MethodNode targetMethod;
    final List<AbstractInsnNode> points;
    final InjectionPoint pointStrategy;
    final int baseSlot;

    PreparedInjector(Injector injector,
                     MethodNode targetMethod,
                     List<AbstractInsnNode> points,
                     InjectionPoint pointStrategy,
                     int baseSlot) {
        this.injector = injector;
        this.targetMethod = targetMethod;
        this.points = points;
        this.pointStrategy = pointStrategy;
        this.baseSlot = baseSlot;
    }

    String targetKey() {
        return targetMethod.name + ":" + targetMethod.desc;
    }
}
