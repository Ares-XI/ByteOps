package io.byteops.shadow;

import io.byteops.internal.asm.ClassInfo;
import io.byteops.internal.asm.ClassInfoReader;
import io.byteops.internal.instrumentation.AsmClassParser;
import io.byteops.internal.instrumentation.JarClassLoader;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Reads class metadata from the jars registered in {@link JarClassLoader} and, when the class is not there,
 * from the system class path resources (this covers JDK classes and test fixtures). Both sources give raw
 * bytes: nothing is loaded.
 */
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

        byte[] bytes = readBytes(internalName);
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

    private byte[] readBytes(String internalName) {
        JarClassLoader loader = JarClassLoader.getInstance();
        if (loader != null) {
            byte[] bytes = loader.getClassBytes(internalName.replace('/', '.'));
            if (bytes != null) return bytes;
        }
        return readSystemResource(internalName + ".class");
    }

    private byte[] readSystemResource(String resource) {
        try (InputStream is = ClassLoader.getSystemResourceAsStream(resource)) {
            if (is == null) return null;
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] data = new byte[4096];
            int read;
            while ((read = is.read(data, 0, data.length)) != -1) buffer.write(data, 0, read);
            return buffer.toByteArray();
        } catch (Throwable t) {
            return null;
        }
    }
}
