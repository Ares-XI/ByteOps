package io.byteops.internal.asm;

import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
public interface Annotated {
    AnnotationData annotation(String descriptor);

    default boolean hasAnnotation(String descriptor) {
        return annotation(descriptor) != null;
    }
}
