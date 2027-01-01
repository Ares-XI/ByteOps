package io.byteops.sourcebuilder.instrumentation;

import io.byteops.internal.format.ModifyClass;
import io.byteops.internal.format.marker.MarkerFlags;
import io.byteops.internal.format.marker.MarkerModifier;
import io.byteops.internal.format.marker.MarkerTarget;
import io.byteops.premainapi.AsmClassModify;
import io.byteops.sourcebuilder.StubGenerator;

import java.util.Collections;
import java.util.List;

public final class ByteOpsClassTransformer {
    // Access constants are plain ints: the generator must not reference org.objectweb.asm
    // (the Gradle daemon has its own ASM).
    private static final int ACC_PUBLIC = 0x0001;
    private static final int ACC_PRIVATE = 0x0002;
    private static final int ACC_PROTECTED = 0x0004;
    private static final MarkerFlags UNLOCK_FLAGS = new MarkerFlags(ACC_PUBLIC, ACC_PRIVATE | ACC_PROTECTED);

    public static byte[] applyBundles(byte[] bytes, List<ModifyClass> bundles) {
        if (bytes == null || bytes.length == 0 || bundles == null || bundles.isEmpty()) return bytes;
        byte[] current = bytes;
        for (ModifyClass bundle : bundles) {
            if (bundle == null) continue;
            try {
                current = AsmClassModify.modify(current, bundle);
            } catch (Throwable t) {
                StubGenerator.warn("failed to apply @Modify class " + bundle.getModifyClassName().replace('/', '.') + ", all changes of this bundle were rolled back: " + t);
            }
        }
        return current;
    }

    public static byte[] unlock(byte[] bytes) {
        if (bytes == null || bytes.length == 0) return bytes;
        MarkerModifier modifier = new MarkerModifier(Collections.singletonList(MarkerTarget.ofClass(UNLOCK_FLAGS)));
        return modifier.modify(bytes);
    }

    private ByteOpsClassTransformer() {}
}
