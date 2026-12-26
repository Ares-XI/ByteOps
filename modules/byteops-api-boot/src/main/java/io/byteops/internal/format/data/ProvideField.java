package io.byteops.internal.format.data;

import io.byteops.internal.format.marker.MarkerFlags;
import org.jetbrains.annotations.ApiStatus;

import java.lang.reflect.Field;

@ApiStatus.Internal
public final class ProvideField {
    private final Field field;
    private final MarkerFlags markers;

    public ProvideField(Field field) {
        this(field, MarkerFlags.EMPTY);
    }

    public ProvideField(Field field, MarkerFlags markers) {
        this.field = field;
        this.markers = markers == null ? MarkerFlags.EMPTY : markers;
    }

    public Field field() {
        return field;
    }

    public MarkerFlags markers() {
        return markers;
    }
}