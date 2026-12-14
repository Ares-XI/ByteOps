package io.byteops.shadow;

import io.byteops.internal.InternalBootManager;
import io.byteops.internal.exceptions.ModifyFormatException;
import io.byteops.internal.format.ModifyClass;
import io.byteops.internal.format.functional.ExtendField;
import io.byteops.internal.format.functional.ExtendMethod;
import io.byteops.internal.format.functional.Injector;
import io.byteops.internal.format.functional.InterfaceImplementation;
import io.byteops.internal.instrumentation.DataCacheRegistry;
import io.byteops.internal.instrumentation.JarClassLoader;
import io.byteops.internal.instrumentation.FormatModifyTransformer;
import io.byteops.internal.util.ClassCodeAnalyze;
import io.byteops.internal.util.ClassLoaderExtend;
import io.byteops.internal.util.DescriptorFormat;
import io.byteops.modify.util.MethodReference;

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

        byte[] original = bytecode;
        List<Injector> injectMethods = new ArrayList<>();
        Map<String, Integer> injectionCounts = new HashMap<>();

        for (ModifyClass modifyClass : cache.getCache()) {
            if (modifyClass == null || modifyClass.getTargetClass() == null) continue;
            if (!modifyClass.getTargetClass().getName().replace('.', '/').equals(className)) continue;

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

                for (ExtendField extendField : modifyClass.getExtendFields()) bytecode = extendField.modify(bytecode);
                for (ExtendMethod extendMethod : modifyClass.getExtendMethods()) bytecode = extendMethod.modify(bytecode);
                for (InterfaceImplementation implementation : modifyClass.getImplementations()) bytecode = implementation.modify(bytecode);

                for (Injector inject : modifyClass.getInjectors()) {
                    MethodReference injectSig = inject.getAnnotation().method();
                    String key = injectSig.method() + ":" + DescriptorFormat.getMethodDescriptor(injectSig);
                    int currentCount = injectionCounts.containsKey(key) ? injectionCounts.get(key) : 0;
                    if (!inject.preparing(bytecode, currentCount)) continue;
                    injectMethods.add(inject);
                    injectionCounts.put(key, currentCount + 1);
                }
            } catch (Throwable t) {
                log("failed to prepare modification " + modifyClass.getModifyClass().getName() + " for " + className, t);
                return original;
            }
        }

        injectMethods.sort(Comparator.comparingInt(Injector::getPriority));
        for (Injector injectMethod : injectMethods) {
            try {
                bytecode = injectMethod.inject(bytecode, loader);
            } catch (Throwable t) {
                log("failed to inject " + injectMethod.getAnnotation().method(), t);
                return original;
            }
        }

        return bytecode;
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
