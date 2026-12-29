package io.byteops.shadow;

import io.byteops.internal.asm.ClassInfo;
import io.byteops.internal.asm.ClassInfoReader;
import io.byteops.internal.instrumentation.AsmClassParser;
import io.byteops.internal.instrumentation.ClassBytes;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

final class ShadowClassParser extends AsmClassParser {
    static final ShadowClassParser instance = new ShadowClassParser();

    static void init() {
        setInstance(instance);
    }

    private final Map<String, ClassInfo> cache = new ConcurrentHashMap<>();
    private final Set<String> missing = ConcurrentHashMap.newKeySet();

    @Override
    public ClassInfo resolve(String internalName) {
        if (internalName == null || internalName.isEmpty()) return null;

        ClassInfo cached = cache.get(internalName);
        if (cached != null) return cached;
        if (missing.contains(internalName)) return null;

        byte[] bytes = ClassBytes.read(internalName);
        if (bytes == null) {
            missing.add(internalName);
            return null;
        }

        ClassInfo info;
        try {
            info = ClassInfoReader.read(bytes);
        } catch (Throwable t) {
            missing.add(internalName);
            return null;
        }
        cache.put(internalName, info);
        return info;
    }

    @Override
    public void clearCache() {
        cache.clear();
        missing.clear();
    }
}
