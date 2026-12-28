package io.byteops.internal.asm;

import org.jetbrains.annotations.ApiStatus;

/**
 * Element that carries annotations parsed from bytecode. Replaces {@link java.lang.reflect.AnnotatedElement}
 * so the parser never has to load the class it inspects.
 */
@ApiStatus.Internal
public interface Annotated {
    /**
     * @param descriptor annotation descriptor, e.g. {@code Lio/byteops/modify/Provide;}
     * @return the annotation or {@code null} when the element is not annotated with it
     */
    AnnotationData annotation(String descriptor);

    default boolean hasAnnotation(String descriptor) {
        return annotation(descriptor) != null;
    }
}
