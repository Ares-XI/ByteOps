package io.byteops.shadow;

import io.byteops.internal.InternalBootManager;
import io.byteops.internal.exceptions.ModifyFormatException;
import io.byteops.internal.format.ModifyClass;
import io.byteops.internal.format.functional.ExtendConstructor;
import io.byteops.internal.format.functional.ExtendField;
import io.byteops.internal.format.functional.ExtendMethod;
import io.byteops.internal.format.functional.inject.InjectionEngine;
import io.byteops.internal.format.functional.inject.Injector;
import io.byteops.internal.format.functional.InterfaceImplementation;
import io.byteops.internal.format.marker.MarkerModifier;
import io.byteops.internal.instrumentation.DataCacheRegistry;
import io.byteops.internal.instrumentation.JarClassLoader;
import io.byteops.internal.instrumentation.FormatModifyTransformer;
import io.byteops.internal.util.ClassCodeAnalyze;
import io.byteops.internal.util.ClassLoaderExtend;

import java.lang.instrument.ClassFileTransformer;
import java.security.ProtectionDomain;
import java.util.*;

final class ShadowModifyTransformer extends FormatModifyTransformer implements ClassFileTransformer {
    static final ShadowModifyTransformer instance = new ShadowModifyTransformer();

    public static void init() {
        setInstance(instance);
    }

    @Override
    public byte[] transform(ClassLoader loader, String className, Class<?> classBeingRedefined, ProtectionDomain protectionDomain, byte[] bytecode) {
        try {
            return transformClass(loader, className, classBeingRedefined, protectionDomain, bytecode);
        } catch (Throwable t) {
            log("failed to transform " + className, t);
            return null;
        }
    }

    private byte[] transformClass(ClassLoader loader, String className, Class<?> classBeingRedefined, ProtectionDomain protectionDomain, byte[] bytecode) {
        if(className == null) return null;
        if(classBeingRedefined != null) {
            log("retransformation is not supported for " + className, null);
            return null;
        }

        DataCacheRegistry cache = DataCacheRegistry.getInstance();
        if(cache == null) return null;

        String binaryName = className.replace("/", ".");
        if (!cache.isTargetPath(binaryName)) return null;
        if (loader == null) {
            log("bootstrap class loader is not supported for " + className, null);
            return null;
        }

        for (Class<?> blockedClass : InternalBootManager.getInstance().getBlockedClasses()) {
            if (blockedClass != null && blockedClass.getName().replace(".", "/").equals(className)) {
                log("modifying this class is unsupported", new ModifyFormatException("modifying this class is unsupported"));
                return null;
            }
        }
        for (String str : unsupportedPaths) {
            if (className.startsWith(str)) {
                log("modifying this class is unsupported", new ModifyFormatException("modifying this class is unsupported"));
                return null;
            }
        }

        ensureLoaderInitialized(loader);

        List<Injector> injectors = new ArrayList<>();

        for (ModifyClass modifyClass : cache.getCache()) {
            if (modifyClass == null || modifyClass.getTargetClass() == null) continue;
            if (!modifyClass.getTargetClass().getName().replace('.', '/').equals(className)) continue;

            // A ModifyClass is applied atomically. Its modifiers add @Extend members that its own
            // injectors reference by name, so a partially applied bundle keeps the class loadable
            // while the injections point at members that do not exist (NoSuchFieldError /
            // NoSuchMethodError at link time). Any failure therefore restores the bytes and the
            // injector list from before this bundle, and keeps the bundles applied successfully.
            byte[] bundleBytes = bytecode;
            int bundleInjectors = injectors.size();
            try {
                byte[] modifyByteCode = JarClassLoader.getInstance().getClassBytes(modifyClass.getModifyClass().getName());
                if (modifyByteCode == null) {
                    log("class bytecode not found in GammaClassLoader cache for " + modifyClass.getModifyClass().getName(), null);
                    continue;
                }

                Set<String> definedClasses = new HashSet<>();
                definedClasses.add(binaryName);
                String[] targetClasses = ClassCodeAnalyze.getClassPathsRecursive(modifyByteCode, loader, className);
                for (String targetClass : targetClasses) defineClassRecursive(loader, targetClass, protectionDomain, definedClasses, className);

                byte[] candidate = bytecode;
                MarkerModifier markers = modifyClass.getMarkers();
                if (markers != null && !markers.isEmpty()) candidate = markers.modify(candidate);
                for (ExtendField extendField : modifyClass.getExtendFields()) candidate = extendField.modify(candidate);
                for (ExtendMethod extendMethod : modifyClass.getExtendMethods()) candidate = extendMethod.modify(candidate);
                for (ExtendConstructor extendConstructor : modifyClass.getExtendConstructors()) candidate = extendConstructor.modify(candidate);
                for (InterfaceImplementation implementation : modifyClass.getImplementations()) candidate = implementation.modify(candidate);

                bytecode = candidate;
                for (Injector inject : modifyClass.getInjectors()) if (inject != null) injectors.add(inject);
            } catch (Throwable t) {
                bytecode = bundleBytes;
                injectors.subList(bundleInjectors, injectors.size()).clear();
                log("failed to apply modification " + modifyClass.getModifyClass().getName() + " to " + className
                        + ", all changes of this modification were rolled back", t);
            }
        }

        if (injectors.isEmpty()) return bytecode;
        return InjectionEngine.apply(bytecode, injectors, loader);
    }


    private void ensureLoaderInitialized(ClassLoader loader) {
        synchronized (acceptedClassLoaders) {
            if (acceptedClassLoaders.contains(loader)) return;
            for (Class<?> targetClass : JarClassLoader.getInstance().getApplyToDefine()) {
                try {
                    loader.loadClass(targetClass.getName());
                } catch (ClassNotFoundException e) {
                    byte[] targetClassBytes = JarClassLoader.getInstance().getClassBytes(targetClass.getName());
                    if (targetClassBytes == null) {
                        log("class bytecode not found in GammaClassLoader cache for " + targetClass.getName(), null);
                        continue;
                    }
                    try {
                        ClassLoaderExtend.defineClass(loader, targetClass.getName(), targetClassBytes, 0, targetClassBytes.length, targetClass.getProtectionDomain());
                    } catch (Throwable t) {
                        log("failed to define " + targetClass.getName(), t);
                    }
                } catch (Throwable t) {
                    log("failed to load " + targetClass.getName(), t);
                }
            }
            acceptedClassLoaders.add(loader);
        }
    }

    private static void log(String message, Throwable throwable) {
        try {
            java.io.PrintStream stream = InternalBootManager.getInstance().getPrintStream();
            if (stream == null) stream = System.out;
            stream.println("[ByteOps][Transformer] " + message);
            if (throwable != null) throwable.printStackTrace(stream);
        } catch (Throwable ignored) {
            // Logging must never break class loading.
        }
    }

    }
