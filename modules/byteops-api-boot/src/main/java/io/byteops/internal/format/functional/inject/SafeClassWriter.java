package io.byteops.internal.format.functional.inject;

import io.byteops.internal.instrumentation.JarClassLoader;
import org.objectweb.asm.ClassWriter;

final class SafeClassWriter extends ClassWriter {
    private final ClassLoader loader;

    SafeClassWriter(int flags, ClassLoader loader) {
        super(flags);
        this.loader = loader;
    }

    @Override
    protected String getCommonSuperClass(String type1, String type2) {
        try {
            Class<?> class1 = load(type1);
            Class<?> class2 = load(type2);
            if (class1 == null || class2 == null) return "java/lang/Object";
            if (class1.isAssignableFrom(class2)) return type1;
            if (class2.isAssignableFrom(class1)) return type2;
            if (class1.isInterface() || class2.isInterface()) return "java/lang/Object";
            do {
                class1 = class1.getSuperclass();
            } while (class1 != null && !class1.isAssignableFrom(class2));
            return class1 == null ? "java/lang/Object" : class1.getName().replace('.', '/');
        } catch (Throwable t) {
            return "java/lang/Object";
        }
    }

    private Class<?> load(String internalName) {
        ClassLoader effective = loader;
        if (effective == null) {
            JarClassLoader jarClassLoader = JarClassLoader.getInstance();
            effective = jarClassLoader == null ? ClassLoader.getSystemClassLoader() : jarClassLoader;
        }
        try {
            return Class.forName(internalName.replace('/', '.'), false, effective);
        } catch (Throwable t) {
            return null;
        }
    }
}
