package io.byteops.internal.format.data;

import io.byteops.internal.asm.FieldInfo;
import io.byteops.internal.format.marker.MarkerFlags;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
public final class ProvideField {
    private final FieldInfo field;
    private final MarkerFlags markers;

    public ProvideField(FieldInfo field) {
        this(field, MarkerFlags.EMPTY);
    }

    public ProvideField(FieldInfo field, MarkerFlags markers) {
        this.field = field;
        this.markers = markers == null ? MarkerFlags.EMPTY : markers;
    }

    public FieldInfo field() {
        return field;
    }

    public MarkerFlags markers() {
        return markers;
    }
}
