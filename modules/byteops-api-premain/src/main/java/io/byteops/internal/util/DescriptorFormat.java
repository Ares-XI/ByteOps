package io.byteops.internal.util;

import org.jetbrains.annotations.ApiStatus;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.MethodNode;

@ApiStatus.Internal
public final class DescriptorFormat {
    public static int getParamIndex(MethodNode method, int paramIndex, int startIndex) {
        int index = startIndex;
        Type[] argTypes = Type.getArgumentTypes(method.desc);
        for (int i = 0; i < paramIndex; i++) index += argTypes[i].getSize();
        return index;
    }

    public static int getReturnOpcode(Type type) {
        if (type == Type.VOID_TYPE) return Opcodes.RETURN;
        if (type == Type.BOOLEAN_TYPE || type == Type.BYTE_TYPE || type == Type.CHAR_TYPE || type == Type.SHORT_TYPE || type == Type.INT_TYPE) return Opcodes.IRETURN;
        if (type == Type.LONG_TYPE) return Opcodes.LRETURN;
        if (type == Type.FLOAT_TYPE) return Opcodes.FRETURN;
        if (type == Type.DOUBLE_TYPE) return Opcodes.DRETURN;
        return Opcodes.ARETURN;
    }

    private DescriptorFormat() {}
}
