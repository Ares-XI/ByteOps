package io.byteops.internal.instrumentation;

import io.byteops.internal.asm.ClassInfo;
import io.byteops.internal.asm.ClassInfoReader;
import io.byteops.internal.asm.MemberLookup;
import io.byteops.internal.exceptions.ModifyFormatException;
import io.byteops.shadow.ShadowUtils;
import org.jetbrains.annotations.ApiStatus;

/**
 * Entry point for reading class metadata as ASM: annotations, members, modifiers and the class hierarchy are
 * taken from class bytes, so the parser never loads a {@code @Modify} class (nor the class it extends) and never
 * runs its static initializer.
 */
@ApiStatus.Internal
public abstract class AsmClassParser {
    private static volatile AsmClassParser instance;

    public static AsmClassParser getInstance() {
        return instance;
    }

    protected static void setInstance(AsmClassParser parser) {
        if (parser != null && parser.getClass().equals(ShadowUtils.SHADOW_CLASS_PARSER)) AsmClassParser.instance = parser;
    }

    /** Reads metadata from already available class bytes. */
    public final ClassInfo parse(byte[] bytecode) {
        return ClassInfoReader.read(bytecode);
    }

    /**
     * @param internalName internal class name, e.g. {@code org/bukkit/util/Vector}
     * @return parsed metadata or {@code null} when the class bytes are unavailable
     */
    public abstract ClassInfo resolve(String internalName);

    public final ClassInfo resolveOrThrow(String internalName, String what) {
        ClassInfo info = resolve(internalName);
        if (info == null) throw new ModifyFormatException("class bytecode not found for " + what + ": " + internalName.replace('/', '.'));
        return info;
    }

    /** Resolver for hierarchy lookups ({@link MemberLookup}). */
    public final MemberLookup.Resolver resolver() {
        return this::resolve;
    }

    public abstract void clearCache();
}
