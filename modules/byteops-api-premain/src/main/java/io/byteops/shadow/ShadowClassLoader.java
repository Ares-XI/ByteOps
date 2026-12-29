package io.byteops.shadow;

import io.byteops.internal.InternalBootManager;
import io.byteops.internal.instrumentation.JarClassLoader;

import java.io.File;
import java.util.jar.JarFile;

final class ShadowClassLoader extends JarClassLoader {
    static final ShadowClassLoader instance = new ShadowClassLoader();

    static void init() {
        setInstance(instance);
    }

    synchronized void registerJar(File jarFile) throws Exception {
        String key = jarFile.getAbsolutePath();
        if (jarFiles.containsKey(key)) return;
        JarFile jar = new JarFile(jarFile);
        JarFile previous = jarFiles.putIfAbsent(key, jar);
        if (previous != null) {
            jar.close();
            return;
        }
        try {
            super.addURL(jarFile.toURI().toURL());
        } catch (Exception e) {
            jarFiles.remove(key, jar);
            try {
                jar.close();
            } catch (Exception closeError) {
                closeError.printStackTrace(InternalBootManager.getInstance().getPrintStream());
            }
            throw e;
        }
    }

    void registerClassToDefine(Class<?> targetClass) {
        applyToDefine.add(targetClass);
    }

    @Override
    public synchronized void close() {
        byteCache.clear();
        classCache.clear();
        applyToDefine.clear();
        synchronized (jarFiles) {
            for (JarFile jar : jarFiles.values()) {
                try {
                    jar.close();
                } catch (Exception e) {
                    e.printStackTrace(InternalBootManager.getInstance().getPrintStream());
                }
            }
            jarFiles.clear();
        }
        try {
            super.close();
        } catch (Exception e) {
            e.printStackTrace(InternalBootManager.getInstance().getPrintStream());
        }
    }
}