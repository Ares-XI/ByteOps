package io.byteops.internal.instrumentation;

import org.jetbrains.annotations.ApiStatus;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

@ApiStatus.Internal
public final class ClassBytes {
    public static byte[] read(String internalName) {
        if (internalName == null || internalName.isEmpty()) return null;

        JarClassLoader loader = JarClassLoader.getInstance();
        if (loader != null) {
            byte[] bytes = loader.getClassBytes(internalName.replace('/', '.'));
            if (bytes != null) return bytes;
        }

        return readSystemResource(internalName + ".class");
    }

    private static byte[] readSystemResource(String resource) {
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

    private ClassBytes() {}
}
