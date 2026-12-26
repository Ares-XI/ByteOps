package io.byteops.internal.format.marker;

import org.jetbrains.annotations.ApiStatus;
import org.objectweb.asm.Opcodes;

import java.lang.annotation.ElementType;

/**
 * A member a marker can be applied to, together with the access flags that are valid for it.
 */
@ApiStatus.Internal
public enum MemberKind {
    CLASS("class", ElementType.TYPE,
            Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL | Opcodes.ACC_ABSTRACT | Opcodes.ACC_SYNTHETIC | Opcodes.ACC_ENUM),
    FIELD("field", ElementType.FIELD,
            Opcodes.ACC_PUBLIC | Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED | Opcodes.ACC_STATIC | Opcodes.ACC_FINAL
                    | Opcodes.ACC_VOLATILE | Opcodes.ACC_TRANSIENT | Opcodes.ACC_SYNTHETIC | Opcodes.ACC_ENUM),
    METHOD("method", ElementType.METHOD,
            Opcodes.ACC_PUBLIC | Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED | Opcodes.ACC_STATIC | Opcodes.ACC_FINAL
                    | Opcodes.ACC_SYNCHRONIZED | Opcodes.ACC_BRIDGE | Opcodes.ACC_VARARGS | Opcodes.ACC_NATIVE
                    | Opcodes.ACC_ABSTRACT | Opcodes.ACC_STRICT | Opcodes.ACC_SYNTHETIC);

    private final String displayName;
    private final ElementType elementType;
    private final int allowedFlags;

    MemberKind(String displayName, ElementType elementType, int allowedFlags) {
        this.displayName = displayName;
        this.elementType = elementType;
        this.allowedFlags = allowedFlags;
    }

    public String displayName() {
        return displayName;
    }

    public ElementType elementType() {
        return elementType;
    }

    public int allowedFlags() {
        return allowedFlags;
    }
}
