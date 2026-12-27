package io.byteops.internal.format.marker;

import io.byteops.modify.Mutable;
import io.byteops.modify.Visible;
import org.jetbrains.annotations.ApiStatus;
import org.objectweb.asm.Opcodes;

import java.lang.reflect.AnnotatedElement;

@ApiStatus.Internal
public final class MarkerResolver {
    private MarkerResolver() {}

    public static MarkerFlags resolve(AnnotatedElement element) {
        if (element == null) return MarkerFlags.EMPTY;

        int add = 0;
        int remove = 0;

        if (element.isAnnotationPresent(Mutable.class)) remove |= Opcodes.ACC_FINAL;
        if (element.isAnnotationPresent(Visible.class)) {
            add |= Opcodes.ACC_PUBLIC;
            remove |= Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED;
        }

        if (add == 0 && remove == 0) return MarkerFlags.EMPTY;
        return new MarkerFlags(add, remove);
    }
}
