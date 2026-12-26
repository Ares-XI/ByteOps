package io.byteops.internal.format;

import io.byteops.internal.exceptions.ModifyFormatException;
import io.byteops.internal.exceptions.ModifyInternalException;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
public interface FunctionalModifier {
    byte[] modify(byte[] bytecode);
}
