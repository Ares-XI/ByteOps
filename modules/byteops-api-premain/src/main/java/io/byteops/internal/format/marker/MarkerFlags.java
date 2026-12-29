package io.byteops.internal.format.marker;

import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
public final class MarkerFlags {
    public static final MarkerFlags EMPTY = new MarkerFlags(0, 0);

    private final int add;
    private final int remove;

    public MarkerFlags(int add, int remove) {
        this.add = add;
        this.remove = remove;
    }

    public int add() {
        return add;
    }

    public int remove() {
        return remove;
    }

    public boolean isEmpty() {
        return add == 0 && remove == 0;
    }

    public int apply(int access) {
        return (access | add) & ~remove;
    }
}
