package io.byteops.internal.format.functional.inject;

import io.byteops.internal.format.functional.inject.point.InjectionPoint;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.List;

public final class PreparedInjector {
    final Injector injector;
    final MethodNode targetMethod;
    final List<AbstractInsnNode> points;
    final InjectionPoint pointStrategy;
    final int baseSlot;
    final int[] localSlots;

    PreparedInjector(Injector injector, MethodNode targetMethod, List<AbstractInsnNode> points, InjectionPoint pointStrategy, int baseSlot, int[] localSlots) {
        this.injector = injector;
        this.targetMethod = targetMethod;
        this.points = points;
        this.pointStrategy = pointStrategy;
        this.baseSlot = baseSlot;
        this.localSlots = localSlots == null ? new int[0] : localSlots;
    }

    String targetKey() {
        return targetMethod.name + ":" + targetMethod.desc;
    }
}
