package io.byteops.internal.format.functional.inject;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.LocalVariableNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

final class LocalSlots {
    private LocalSlots() {}

    static List<LocalVariableNode> userLocals(MethodNode target) {
        List<LocalVariableNode> unique = new ArrayList<>();
        if (target.localVariables == null || target.localVariables.isEmpty()) return unique;

        int argsEndSlot = (target.access & Opcodes.ACC_STATIC) == 0 ? 1 : 0;
        for (Type argumentType : Type.getArgumentTypes(target.desc)) argsEndSlot += argumentType.getSize();

        Map<Integer, Boolean> seen = new HashMap<>();
        for (LocalVariableNode local : target.localVariables) {
            if (local.index < argsEndSlot) continue;
            if (seen.put(local.index, Boolean.TRUE) == null) unique.add(local);
        }
        unique.sort(Comparator.comparingInt(left -> left.index));
        return unique;
    }

    static int[] slots(MethodNode target, int maxLocalIndex) {
        int[] slots = new int[Math.max(maxLocalIndex + 1, 0)];
        Arrays.fill(slots, -1);
        if (slots.length == 0) return slots;
        List<LocalVariableNode> locals = userLocals(target);
        for (int i = 0; i < locals.size() && i < slots.length; i++) slots[i] = locals.get(i).index;
        return slots;
    }

    static Map<AbstractInsnNode, Integer> positions(MethodNode target) {
        Map<AbstractInsnNode, Integer> positions = new IdentityHashMap<>();
        int index = 0;
        for (AbstractInsnNode insn = target.instructions.getFirst(); insn != null; insn = insn.getNext()) positions.put(insn, index++);
        return positions;
    }

    static boolean inScope(MethodNode target, int slot, String descriptor, AbstractInsnNode anchor, Map<AbstractInsnNode, Integer> positions) {
        if (target.localVariables == null) return false;
        Integer anchorPosition = positions.get(anchor);
        if (anchorPosition == null) return false;

        for (LocalVariableNode local : target.localVariables) {
            if (local.index != slot || !local.desc.equals(descriptor)) continue;
            Integer start = positions.get(local.start);
            Integer end = positions.get(local.end);
            if (start == null || end == null) continue;
            if (anchorPosition >= start && anchorPosition <= end) return true;
        }
        return false;
    }
}
