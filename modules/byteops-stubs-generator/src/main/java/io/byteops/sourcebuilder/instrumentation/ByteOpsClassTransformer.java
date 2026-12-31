package io.byteops.sourcebuilder.instrumentation;

import io.byteops.internal.format.ModifyClass;
import io.byteops.internal.format.marker.MarkerFlags;
import io.byteops.internal.format.marker.MarkerModifier;
import io.byteops.internal.format.marker.MarkerTarget;
import io.byteops.premainapi.AsmClassModify;
import io.byteops.sourcebuilder.StubGenerator;

import java.util.Collections;
import java.util.List;

/**
 * Bytecode transformations of the stubs jar: the {@code @Modify} bundles of a target class and the
 * {@code unlock} of a class ({@code public} + its {@code InnerClasses} entry).
 *
 * <p>The access constants are plain {@code int}s: the generator must not reference
 * {@code org.objectweb.asm} (the Gradle daemon has its own ASM).
 */
public final class ByteOpsClassTransformer {
    private static final int ACC_PUBLIC = 0x0001;
    private static final int ACC_PRIVATE = 0x0002;
    private static final int ACC_PROTECTED = 0x0004;
    private static final MarkerFlags UNLOCK_FLAGS = new MarkerFlags(ACC_PUBLIC, ACC_PRIVATE | ACC_PROTECTED);

    /**
     * Applies the bundles of one target class in order. A failing bundle is reported with WARN and
     * rolled back (the other bundles are still applied), like the runtime transformer does.
     *
     * @param bytes   classfile of the target class
     * @param bundles bundles of this target in config order
     * @return transformed classfile (the input array when there are no bundles)
     */
    public static byte[] applyBundles(byte[] bytes, List<ModifyClass> bundles) {
        if (bytes == null || bytes.length == 0 || bundles == null || bundles.isEmpty()) {
            return bytes;
        }
        byte[] current = bytes;
        for (ModifyClass bundle : bundles) {
            if (bundle == null) {
                continue;
            }
            try {
                current = AsmClassModify.modify(current, bundle);
            } catch (Throwable t) {
                StubGenerator.warn("failed to apply @Modify class " + bundle.getModifyClassName().replace('/', '.')
                        + ", all changes of this bundle were rolled back: " + t);
            }
        }
        return current;
    }

    /**
     * Makes the class {@code public} (and its own {@code InnerClasses} entry), members untouched.
     *
     * @param bytes classfile
     * @return transformed classfile
     */
    public static byte[] unlock(byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            return bytes;
        }
        MarkerModifier modifier = new MarkerModifier(Collections.singletonList(MarkerTarget.ofClass(UNLOCK_FLAGS)));
        return modifier.modify(bytes);
    }

    private ByteOpsClassTransformer() {}
}
