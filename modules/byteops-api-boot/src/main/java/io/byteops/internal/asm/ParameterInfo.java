package io.byteops.internal.asm;

import org.jetbrains.annotations.ApiStatus;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Method or constructor parameter as described by the method descriptor, with the annotations that were
 * declared on the parameter in the source ({@code @Arg}, {@code @Local}).
 */
@ApiStatus.Internal
public final class ParameterInfo implements Annotated {
    private final int index;
    private final String desc;
    private final Map<String, AnnotationData> annotations;

    public ParameterInfo(int index, String desc, Map<String, AnnotationData> annotations) {
        this.index = index;
        this.desc = desc;
        this.annotations = annotations == null || annotations.isEmpty()
                ? Collections.<String, AnnotationData>emptyMap()
                : Collections.unmodifiableMap(new LinkedHashMap<>(annotations));
    }

    public int index() {
        return index;
    }

    public String desc() {
        return desc;
    }

    @Override
    public AnnotationData annotation(String descriptor) {
        return annotations.get(descriptor);
    }

    @Override
    public String toString() {
        return "#" + index + ":" + desc;
    }
}
