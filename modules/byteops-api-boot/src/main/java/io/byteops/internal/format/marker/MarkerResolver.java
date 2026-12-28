package io.byteops.internal.format.marker;

import io.byteops.internal.asm.Annotated;
import io.byteops.internal.format.ModifyAnnotations;
import org.jetbrains.annotations.ApiStatus;
import org.objectweb.asm.Opcodes;

@ApiStatus.Internal
public final class MarkerResolver {
    private MarkerResolver() {}

    public static MarkerFlags resolve(Annotated element) {
        if (element == null) return MarkerFlags.EMPTY;

        int add = 0;
        int remove = 0;

        if (element.hasAnnotation(ModifyAnnotations.MUTABLE)) remove |= Opcodes.ACC_FINAL;
        if (element.hasAnnotation(ModifyAnnotations.VISIBLE)) {
            add |= Opcodes.ACC_PUBLIC;
            remove |= Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED;
        }

        if (add == 0 && remove == 0) return MarkerFlags.EMPTY;
        return new MarkerFlags(add, remove);
    }
}
