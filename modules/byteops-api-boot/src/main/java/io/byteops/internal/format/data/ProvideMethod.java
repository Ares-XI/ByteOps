package io.byteops.internal.format.data;

import io.byteops.internal.asm.MethodInfo;
import io.byteops.internal.format.marker.MarkerFlags;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
public final class ProvideMethod {
    private final MethodInfo method;
    private final MarkerFlags markers;

    public ProvideMethod(MethodInfo method) {
        this(method, MarkerFlags.EMPTY);
    }

    public ProvideMethod(MethodInfo method, MarkerFlags markers) {
        this.method = method;
        this.markers = markers == null ? MarkerFlags.EMPTY : markers;
    }

    public MethodInfo method() {
        return method;
    }

    public MarkerFlags markers() {
        return markers;
    }
}
