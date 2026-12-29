package io.byteops.internal.format.functional.inject.codegen;

import io.byteops.internal.exceptions.ModifyInternalException;

public final class SlotAllocator {
    public static final int MAX_LOCALS = 65535;

    private final String owner;
    private int next;

    public SlotAllocator(String owner, int firstFree) {
        this.owner = owner;
        this.next = Math.max(firstFree, 0);
    }

    public int allocate(int count) {
        if (count < 0) throw new ModifyInternalException("negative local slot request (" + count + ") in " + owner);
        long end = (long) next + count;
        if (end > MAX_LOCALS) {
            throw new ModifyInternalException("not enough local slots in " + owner + ": requested " + count + " slot(s) at local " + next + ", maxLocals limit is " + MAX_LOCALS);
        }
        int base = next;
        next = (int) end;
        return base;
    }

    public int nextFree() {
        return next;
    }
}
