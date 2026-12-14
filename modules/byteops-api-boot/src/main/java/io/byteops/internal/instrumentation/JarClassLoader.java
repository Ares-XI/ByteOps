package io.byteops.internal.instrumentation;

import io.byteops.internal.InternalBootManager;
import io.byteops.shadow.ShadowUtils;
import org.jetbrains.annotations.ApiStatus;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

@ApiStatus.Internal
public abstract class JarClassLoader extends URLClassLoader implements AutoCloseable {
    private static volatile JarClassLoader instance;

    public static JarClassLoader getInstance() {
        return instance;
    }

    protected static void setInstance(JarClassLoader instance) {
        if(instance.getClass().equals(ShadowUtils.SHADOW_CLASS_LOADER)) JarClassLoader.instance = instance;
    }

    protected final Map<String, byte[]> byteCache = new ConcurrentHashMap<>();
    protected final Map<String, Class<?>> classCache = new ConcurrentHashMap<>();
    protected final Map<String, JarFile> jarFiles = new ConcurrentHashMap<>();
    protected final Set<Class<?>> applyToDefine = ConcurrentHashMap.newKeySet();

    public final Map<String, JarFile> getJarFiles() {
        return jarFiles;
    }

    public final Set<Class<?>> getApplyToDefine() {
        return applyToDefine;
    }

    @Override
    protected final Class<?> findClass(String name) throws ClassNotFoundException {
        Class<?> cached = classCache.get(name);
        if (cached != null) return cached;

        synchronized (getClassLoadingLock(name)) {
            cached = classCache.get(name);
            if (cached != null) return cached;

            byte[] bytes = getClassBytes(name);
            if (bytes == null) throw new ClassNotFoundException(name);

            Class<?> clazz = defineClass(name, bytes, 0, bytes.length);
            classCache.put(name, clazz);
            return clazz;
        }
    }

    public final byte[] getClassBytes(String className) {
        byte[] cached = byteCache.get(className);
        if (cached != null) return cached;

        String classPath = className.replace('.', '/') + ".class";
        Map<String, JarFile> jarFiles = getJarFiles();

        synchronized (jarFiles) {
            for (JarFile jar : jarFiles.values()) {
                try {
                    JarEntry entry = jar.getJarEntry(classPath);
                    if (entry != null) {
                        try (InputStream is = jar.getInputStream(entry)) {
                            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                            byte[] data = new byte[4096];
                            int bytesRead;

                            while ((bytesRead = is.read(data, 0, data.length)) != -1) buffer.write(data, 0, bytesRead);

                            byte[] bytes = buffer.toByteArray();
                            byteCache.put(className, bytes);
                            return bytes;
                        }
                    }
                } catch (Exception e) {
                    e.printStackTrace(InternalBootManager.getInstance().getPrintStream());
                }
            }
        }

        return null;
    }

    public JarClassLoader() {
        super(new URL[0]);
    }
}