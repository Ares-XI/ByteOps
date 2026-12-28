package io.byteops.internal.instrumentation;

import java.io.File;
import java.util.jar.JarFile;

/**
 * Test-only class loader used to make modify-class bytecode available to
 * the injection pipeline without starting a real agent.
 */
public final class TestJarClassLoader extends JarClassLoader {
    public TestJarClassLoader() {
        super();
    }

    public void addJar(File file) throws Exception {
        jarFiles.put(file.getAbsolutePath(), new JarFile(file));
    }

    /** {@code true} when the class was actually defined by this loader. */
    public boolean isLoaded(String binaryName) {
        return classCache.containsKey(binaryName);
    }

    @Override
    public void close() {
        for (JarFile jar : jarFiles.values()) {
            try {
                jar.close();
            } catch (Exception ignored) {
            }
        }
        jarFiles.clear();
    }
}
