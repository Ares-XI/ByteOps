package io.byteops.internal.format.data;

import io.byteops.internal.format.marker.MarkerFlags;
import org.jetbrains.annotations.ApiStatus;

import java.lang.reflect.Method;

@ApiStatus.Internal
public final class ProvideMethod {
    private final Method method;
    private final MarkerFlags markers;

    public ProvideMethod(Method method) {
        this(method, MarkerFlags.EMPTY);
    }

    public ProvideMethod(Method method, MarkerFlags markers) {
        this.method = method;
        this.markers = markers == null ? MarkerFlags.EMPTY : markers;
    }

    public Method method() {
        return method;
    }

    /**
     * Access flags the source declares with marker annotations; they are applied to the target method
     * before the source and the target are compared.
     */
    public MarkerFlags markers() {
        return markers;
    }
}