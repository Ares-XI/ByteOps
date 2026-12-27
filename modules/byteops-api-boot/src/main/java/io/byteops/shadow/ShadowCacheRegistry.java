package io.byteops.shadow;

import io.byteops.internal.InternalBootManager;
import io.byteops.internal.exceptions.ModifyFormatException;
import io.byteops.internal.exceptions.ModifyInternalException;
import io.byteops.internal.format.ModifyClass;
import io.byteops.internal.format.data.ProvideField;
import io.byteops.internal.format.data.ProvideMethod;
import io.byteops.internal.format.functional.ExtendConstructor;
import io.byteops.internal.format.functional.ExtendField;
import io.byteops.internal.format.functional.ExtendMethod;
import io.byteops.internal.format.functional.inject.Injector;
import io.byteops.internal.format.functional.InterfaceImplementation;
import io.byteops.internal.format.marker.MarkerFlags;
import io.byteops.internal.format.marker.MarkerModifier;
import io.byteops.internal.format.marker.MarkerResolver;
import io.byteops.internal.format.marker.MarkerTarget;
import io.byteops.internal.instrumentation.DataCacheRegistry;
import io.byteops.internal.instrumentation.JarClassLoader;
import io.byteops.internal.instrumentation.MultiJsonParser;
import io.byteops.internal.util.DescriptorFormat;
import io.byteops.internal.util.ModifyConfigFormat;
import io.byteops.modify.*;
import io.byteops.modify.util.InjectResult;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.*;

final class ShadowCacheRegistry extends DataCacheRegistry {
    static final ShadowCacheRegistry instance = new ShadowCacheRegistry();

    static void init() {
        setInstance(instance);
    }

    void clearCache() {
        super.clear();
    }

    public void loadCache() {
        List<ModifyConfigFormat> parsed;
        try {
            parsed = MultiJsonParser.getInstance().loadAllModifyConfigs();
        } catch (Throwable t) {
            t.printStackTrace(InternalBootManager.getInstance().getPrintStream());
            return;
        }

        if (parsed == null) return;
        InternalBootManager.getInstance().getPrintStream().println("Find " + parsed.size() + " " + InternalBootManager.getInstance().getJsonName() + ".json files");

        if(parsed.toArray().length != 0) {
            InternalBootManager.getInstance().getPrintStream().println("Start parsing");
            if(InternalBootManager.getInstance().isLogParser()) InternalBootManager.getInstance().getPrintStream().println();
        }
        else {
            InternalBootManager.getInstance().getPrintStream().println("Skip parsing");
            return;
        }

        Set<String> parsedModifyClasses = new HashSet<>();

        for(ModifyConfigFormat format: parsed) {
            if (format == null) continue;
            List<String> classpath = format.classpath == null ? Collections.<String>emptyList() : format.classpath;
            List<String> modify = format.modify == null ? Collections.<String>emptyList() : format.modify;

            for (String path: classpath) {
                if (path == null) continue;
                try {
                    ShadowClassLoader.instance.registerClassToDefine(JarClassLoader.getInstance().loadClass(path));
                } catch (ClassNotFoundException e) {
                    new ModifyInternalException(e).printStackTrace(InternalBootManager.getInstance().getPrintStream());
                } catch (Throwable t) {
                    t.printStackTrace(InternalBootManager.getInstance().getPrintStream());
                }
            }

            for(String path: modify) {
                if (path == null || !parsedModifyClasses.add(path)) continue;
                try {
                    if(InternalBootManager.getInstance().isLogParser()) {
                        InternalBootManager.getInstance().getPrintStream().println("[Parser]: visted class: " + path);
                        InternalBootManager.getInstance().getPrintStream().println();
                    }
                    Class<?> modifyClass = JarClassLoader.getInstance().loadClass(path);

                    if(modifyClass.isAnnotation() || modifyClass.isInterface() || modifyClass.isEnum()) {
                        new ModifyFormatException("@Modify class must be abstract").printStackTrace(InternalBootManager.getInstance().getPrintStream());
                        continue;
                    }
                    if(!Modifier.isAbstract(modifyClass.getModifiers())) {
                        new ModifyFormatException("@Modify class must be abstract").printStackTrace(InternalBootManager.getInstance().getPrintStream());
                        continue;
                    }
                    if(!modifyClass.isAnnotationPresent(Modify.class)) {
                        new ModifyFormatException("class must be annotated by @Modify").printStackTrace(InternalBootManager.getInstance().getPrintStream());
                        continue;
                    }

                    Class<?> targetClass;
                    try {
                        targetClass = modifyClass.getAnnotation(Modify.class).value();
                        if (targetClass == null) throw new ModifyFormatException("@Modify target is null");
                        JarClassLoader.getInstance().loadClass(targetClass.getName());
                    } catch (ClassNotFoundException e) {
                        e.printStackTrace(InternalBootManager.getInstance().getPrintStream());
                        continue;
                    } catch (Throwable t) {
                        t.printStackTrace(InternalBootManager.getInstance().getPrintStream());
                        continue;
                    }
                    if (hasTarget(targetClass)) {
                        new ModifyFormatException("target class is already registered: " + targetClass.getName()).printStackTrace(InternalBootManager.getInstance().getPrintStream());
                        continue;
                    }
                    List<ProvideField> provideFields = new ArrayList<>();
                    List<ProvideMethod> provideMethods = new ArrayList<>();
                    List<ExtendField> extendFields = new ArrayList<>();
                    List<ExtendMethod> extendMethods = new ArrayList<>();
                    List<ExtendConstructor> extendConstructors = new ArrayList<>();
                    List<Injector> injectMethodsList = new ArrayList<>();
                    List<InterfaceImplementation> interfaceImplementationList = new ArrayList<>();
                    Set<String> extendMethodKeys = new HashSet<>();
                    Set<String> constructorKeys = new HashSet<>();
                    List<MarkerTarget> markerTargets = new ArrayList<>();

                    MarkerFlags classMarkers;
                    try {
                        classMarkers = MarkerResolver.resolve(modifyClass);
                    } catch (Throwable t) {
                        t.printStackTrace(InternalBootManager.getInstance().getPrintStream());
                        continue;
                    }
                    if (!classMarkers.isEmpty()) markerTargets.add(MarkerTarget.ofClass(classMarkers));

                    List<Method> tempExtendMethods = new ArrayList<>();
                    List<Method> tempInjectMethods = new ArrayList<>();
                    List<java.lang.reflect.Constructor<?>> tempConstructors = new ArrayList<>();
                    Map<Method, MarkerFlags> extendMethodMarkers = new LinkedHashMap<>();

                    for(Class<?> interfaceClass: modifyClass.getInterfaces()) {
                        try {
                            JarClassLoader.getInstance().loadClass(interfaceClass.getName());
                        } catch (ClassNotFoundException e) {
                            e.printStackTrace(InternalBootManager.getInstance().getPrintStream());
                            continue;
                        }

                        try {
                            interfaceImplementationList.add(new InterfaceImplementation(targetClass, interfaceClass));
                        } catch (Throwable t) {
                            t.printStackTrace(InternalBootManager.getInstance().getPrintStream());
                        }
                    }

                    for(Field field: modifyClass.getDeclaredFields()) {
                        if(field.isAnnotationPresent(Provide.class) && field.isAnnotationPresent(Extend.class)) {
                            new ModifyFormatException("field cannot be annotated by @Provide and @Extend").printStackTrace(InternalBootManager.getInstance().getPrintStream());
                            continue;
                        }

                        MarkerFlags fieldMarkers;
                        try {
                            fieldMarkers = MarkerResolver.resolve(field);
                        } catch (Throwable t) {
                            t.printStackTrace(InternalBootManager.getInstance().getPrintStream());
                            continue;
                        }

                        if(!field.isAnnotationPresent(Provide.class) && !field.isAnnotationPresent(Extend.class) && !fieldMarkers.isEmpty()) {
                            new ModifyFormatException("markers on field " + field.getName() + " require @Provide or @Extend").printStackTrace(InternalBootManager.getInstance().getPrintStream());
                            continue;
                        }

                        if(field.isAnnotationPresent(Provide.class)) {
                            try {
                                validateProvideField(field, targetClass, fieldMarkers);
                                provideFields.add(new ProvideField(field, fieldMarkers));
                                if (!fieldMarkers.isEmpty()) markerTargets.add(MarkerTarget.ofField(field.getName(), DescriptorFormat.getDescriptor(field.getType()), fieldMarkers));
                            } catch (Throwable t) {
                                t.printStackTrace(InternalBootManager.getInstance().getPrintStream());
                            }
                        }
                        if(field.isAnnotationPresent(Extend.class)) {
                            try {
                                validateExtendField(field, targetClass);
                                extendFields.add(new ExtendField(field, targetClass, fieldMarkers));
                            } catch (Throwable t) {
                                t.printStackTrace(InternalBootManager.getInstance().getPrintStream());
                            }
                        }
                    }

                    for(Method method: modifyClass.getDeclaredMethods()) {
                        if(method.isAnnotationPresent(Provide.class) && method.isAnnotationPresent(Extend.class)) {
                            new ModifyFormatException("method cannot be annotated by @Provide and @Extend").printStackTrace(InternalBootManager.getInstance().getPrintStream());
                            continue;
                        }
                        if(method.isAnnotationPresent(Provide.class) && method.isAnnotationPresent(Inject.class)) {
                            new ModifyFormatException("method cannot be annotated by @Provide and @Inject").printStackTrace(InternalBootManager.getInstance().getPrintStream());
                            continue;
                        }
                        if(method.isAnnotationPresent(Extend.class) && method.isAnnotationPresent(Inject.class)) {
                            new ModifyFormatException("method cannot be annotated by @Extend and @Inject").printStackTrace(InternalBootManager.getInstance().getPrintStream());
                            continue;
                        }

                        MarkerFlags methodMarkers;
                        try {
                            methodMarkers = MarkerResolver.resolve(method);
                        } catch (Throwable t) {
                            t.printStackTrace(InternalBootManager.getInstance().getPrintStream());
                            continue;
                        }

                        if(method.isAnnotationPresent(Inject.class) && !methodMarkers.isEmpty()) {
                            new ModifyFormatException("markers cannot be applied to @Inject method " + method.getName()).printStackTrace(InternalBootManager.getInstance().getPrintStream());
                            continue;
                        }
                        if(!method.isAnnotationPresent(Provide.class) && !method.isAnnotationPresent(Extend.class) && !method.isAnnotationPresent(Inject.class) && !methodMarkers.isEmpty()) {
                            new ModifyFormatException("markers on method " + method.getName() + " require @Provide or @Extend").printStackTrace(InternalBootManager.getInstance().getPrintStream());
                            continue;
                        }

                        if(method.isAnnotationPresent(Provide.class)) {
                            try {
                                validateProvideMethod(method, targetClass, methodMarkers);
                                provideMethods.add(new ProvideMethod(method, methodMarkers));
                                if (!methodMarkers.isEmpty()) markerTargets.add(MarkerTarget.ofMethod(method.getName(), DescriptorFormat.getMethodDescriptor(method), methodMarkers));
                            } catch (Throwable t) {
                                t.printStackTrace(InternalBootManager.getInstance().getPrintStream());
                            }
                        }
                        if(method.isAnnotationPresent(Extend.class)) {
                            if(Modifier.isAbstract(method.getModifiers()) || Modifier.isNative(method.getModifiers())) {
                                new ModifyFormatException("@Extend method cannot be abstract/native").printStackTrace(InternalBootManager.getInstance().getPrintStream());
                                continue;
                            }
                            String extendKey = method.getName() + ":" + DescriptorFormat.getMethodDescriptor(method);
                            if (!extendMethodKeys.add(extendKey)) {
                                new ModifyFormatException("duplicate @Extend method: " + extendKey).printStackTrace(InternalBootManager.getInstance().getPrintStream());
                                continue;
                            }
                            try {
                                validateExtendMethod(method, targetClass);
                            } catch (Throwable t) {
                                t.printStackTrace(InternalBootManager.getInstance().getPrintStream());
                                continue;
                            }
                            tempExtendMethods.add(method);
                            extendMethodMarkers.put(method, methodMarkers);
                        }
                        if(method.isAnnotationPresent(Inject.class)) {
                            if(!InjectResult.class.isAssignableFrom(method.getReturnType())) {
                                new ModifyFormatException("method must return InjectResult: " + method.getReturnType().getName() + ", " + InjectResult.class.getName()).printStackTrace(InternalBootManager.getInstance().getPrintStream());
                                continue;
                            }

                            tempInjectMethods.add(method);
                        }
                    }

                    for(java.lang.reflect.Constructor<?> constructor: modifyClass.getDeclaredConstructors()) {
                        boolean addConstructor = constructor.isAnnotationPresent(Constructor.class);

                        MarkerFlags constructorMarkers;
                        try {
                            constructorMarkers = MarkerResolver.resolve(constructor);
                        } catch (Throwable t) {
                            t.printStackTrace(InternalBootManager.getInstance().getPrintStream());
                            continue;
                        }

                        if(addConstructor) {
                            if(!constructorMarkers.isEmpty()) {
                                new ModifyFormatException("markers cannot be applied to @Constructor " + constructor).printStackTrace(InternalBootManager.getInstance().getPrintStream());
                                continue;
                            }
                            if(Modifier.isAbstract(constructor.getModifiers()) || Modifier.isNative(constructor.getModifiers())) {
                                new ModifyFormatException("@Constructor cannot be abstract/native: " + constructor).printStackTrace(InternalBootManager.getInstance().getPrintStream());
                                continue;
                            }
                            String constructorKey = "<init>" + DescriptorFormat.getConstructorDescriptor(constructor);
                            if(!constructorKeys.add(constructorKey)) {
                                new ModifyFormatException("duplicate @Constructor: " + constructorKey).printStackTrace(InternalBootManager.getInstance().getPrintStream());
                                continue;
                            }
                            try {
                                validateExtendConstructor(modifyClass, constructor, targetClass);
                            } catch (Throwable t) {
                                t.printStackTrace(InternalBootManager.getInstance().getPrintStream());
                                continue;
                            }
                            tempConstructors.add(constructor);
                            continue;
                        }

                        if(constructorMarkers.isEmpty()) continue;
                        if(!constructor.isAnnotationPresent(Visible.class) || constructor.isAnnotationPresent(Mutable.class)) {
                            new ModifyFormatException("only @Visible can be applied to a constructor: " + constructor).printStackTrace(InternalBootManager.getInstance().getPrintStream());
                            continue;
                        }
                        try {
                            validateMarkerConstructor(constructor, targetClass);
                            markerTargets.add(MarkerTarget.ofMethod("<init>", DescriptorFormat.getConstructorDescriptor(constructor), constructorMarkers));
                        } catch (Throwable t) {
                            t.printStackTrace(InternalBootManager.getInstance().getPrintStream());
                        }
                    }

                    if(modifyClass.isAnnotationPresent(Modify.class)) {
                        for (Method method : tempExtendMethods) {
                            try {
                                extendMethods.add(
                                        new ExtendMethod(
                                                method, targetClass,
                                                provideFields.toArray(new ProvideField[0]),
                                                provideMethods.toArray(new ProvideMethod[0]),
                                                extendFields.toArray(new ExtendField[0]),
                                                new ExtendMethod[0],
                                                extendMethodMarkers.get(method)
                                        )
                                );
                            } catch (Throwable t) {
                                t.printStackTrace(InternalBootManager.getInstance().getPrintStream());
                            }
                        }
                        for (ExtendMethod um : extendMethods) {
                            try {
                                um.updateMethodMap(extendMethods.toArray(new ExtendMethod[0]));
                            } catch (Throwable t) {
                                t.printStackTrace(InternalBootManager.getInstance().getPrintStream());
                            }
                        }
                        for (java.lang.reflect.Constructor<?> constructor : tempConstructors) {
                            try {
                                extendConstructors.add(new ExtendConstructor(
                                        constructor,
                                        targetClass,
                                        provideFields.toArray(new ProvideField[0]),
                                        provideMethods.toArray(new ProvideMethod[0]),
                                        extendFields.toArray(new ExtendField[0]),
                                        extendMethods.toArray(new ExtendMethod[0])
                                ));
                            } catch (Throwable t) {
                                t.printStackTrace(InternalBootManager.getInstance().getPrintStream());
                            }
                        }
                        for (ExtendConstructor constructor : extendConstructors) {
                            try {
                                constructor.updateConstructorMap(extendConstructors.toArray(new ExtendConstructor[0]));
                            } catch (Throwable t) {
                                t.printStackTrace(InternalBootManager.getInstance().getPrintStream());
                            }
                        }
                        for (Method method : tempInjectMethods) {
                            try {
                                injectMethodsList.add(new Injector(
                                        method,
                                        targetClass,
                                        provideFields.toArray(new ProvideField[0]),
                                        extendFields.toArray(new ExtendField[0]),
                                        provideMethods.toArray(new ProvideMethod[0]),
                                        extendMethods.toArray(new ExtendMethod[0])
                                ));
                            } catch (Throwable t) {
                                t.printStackTrace(InternalBootManager.getInstance().getPrintStream());
                            }
                        }
                    }


                    ModifyClass modifyClassRef = new ModifyClass(
                            modifyClass,
                            targetClass,
                            provideFields.toArray(new ProvideField[0]),
                            extendFields.toArray(new ExtendField[0]),
                            provideMethods.toArray(new ProvideMethod[0]),
                            extendMethods.toArray(new ExtendMethod[0]),
                            extendConstructors.toArray(new ExtendConstructor[0]),
                            injectMethodsList.toArray(new Injector[0]),
                            interfaceImplementationList.toArray(new InterfaceImplementation[0]),
                            new MarkerModifier(markerTargets)
                    );

                    modifyClasses.add(modifyClassRef);

                    if(InternalBootManager.getInstance().isLogParser()) {
                        for (ProvideField field : modifyClassRef.getProvideFields()) {
                            InternalBootManager.getInstance().getPrintStream().println("[Parser]: serialize ProvideField: ");
                            InternalBootManager.getInstance().getPrintStream().println("- name: " + field.field().getName());
                            InternalBootManager.getInstance().getPrintStream().println("- type: " + field.field().getType());
                            InternalBootManager.getInstance().getPrintStream().println();
                        }
                        for (ProvideMethod method : modifyClassRef.getProvideMethods()) {
                            InternalBootManager.getInstance().getPrintStream().println("[Parser]: serialize ProvideMethod: ");
                            InternalBootManager.getInstance().getPrintStream().println("- name: " + method.method().getName());
                            InternalBootManager.getInstance().getPrintStream().println("- parameters: " + Arrays.toString(method.method().getParameters()));
                            InternalBootManager.getInstance().getPrintStream().println("- return type: " + method.method().getReturnType());
                            InternalBootManager.getInstance().getPrintStream().println();
                        }
                        for (ExtendField field : modifyClassRef.getExtendFields()) {
                            InternalBootManager.getInstance().getPrintStream().println("[Parser]: serialize ExtendField: ");
                            InternalBootManager.getInstance().getPrintStream().println("- name: " + field.getField().getName());
                            InternalBootManager.getInstance().getPrintStream().println("- type: " + field.getField().getType());
                            InternalBootManager.getInstance().getPrintStream().println();
                        }
                        for (ExtendMethod method : modifyClassRef.getExtendMethods()) {
                            InternalBootManager.getInstance().getPrintStream().println("[Parser]: serialize ExtendMethod: ");
                            InternalBootManager.getInstance().getPrintStream().println("- name: " + method.getMethod().getName());
                            InternalBootManager.getInstance().getPrintStream().println("- parameters: " + Arrays.toString(method.getMethod().getParameters()));
                            InternalBootManager.getInstance().getPrintStream().println("- return type: " + method.getMethod().getReturnType());
                            InternalBootManager.getInstance().getPrintStream().println();
                        }
                        for (ExtendConstructor constructor : modifyClassRef.getExtendConstructors()) {
                            InternalBootManager.getInstance().getPrintStream().println("[Parser]: serialize ExtendConstructor: ");
                            InternalBootManager.getInstance().getPrintStream().println("- constructor: " + constructor.getConstructor());
                            InternalBootManager.getInstance().getPrintStream().println();
                        }
                        for (InterfaceImplementation implementation : modifyClassRef.getImplementations()) {
                            InternalBootManager.getInstance().getPrintStream().println("[Parser]: serialize Implementation: ");
                            InternalBootManager.getInstance().getPrintStream().println("- interface: " + implementation.getClass().getName());
                            InternalBootManager.getInstance().getPrintStream().println();
                        }
                        for (Injector injector : modifyClassRef.getInjectors()) {
                            InternalBootManager.getInstance().getPrintStream().println("[Parser]: serialize Injector: ");
                            InternalBootManager.getInstance().getPrintStream().println("- method: " + injector.getAnnotation().method());
                            InternalBootManager.getInstance().getPrintStream().println("- - method: " + injector.getAnnotation().method().method());
                            InternalBootManager.getInstance().getPrintStream().println("- - parameters: " + Arrays.toString(injector.getAnnotation().method().parameters()));
                            InternalBootManager.getInstance().getPrintStream().println("- - result: " + injector.getAnnotation().method().result());
                            InternalBootManager.getInstance().getPrintStream().println("- point: " + injector.getAnnotation().at());
                            InternalBootManager.getInstance().getPrintStream().println("- index: " + injector.getAnnotation().index());
                            InternalBootManager.getInstance().getPrintStream().println("- priority: " + injector.getPriority());
                            InternalBootManager.getInstance().getPrintStream().println();
                        }
                    }

                } catch (ClassNotFoundException e) {
                    e.printStackTrace(InternalBootManager.getInstance().getPrintStream());
                }
            }
        }
    }

    static void validateProvideField(Field source, Class<?> targetClass, MarkerFlags markers) {
        if (source == null || targetClass == null) throw new ModifyFormatException("invalid @Provide field");
        Field target;
        try {
            target = targetClass.getDeclaredField(source.getName());
        } catch (NoSuchFieldException e) {
            try {
                target = targetClass.getField(source.getName());
            } catch (NoSuchFieldException publicMiss) {
                throw new ModifyFormatException("@Provide field not found in target: " + targetClass.getName() + "." + source.getName());
            }
        }
        if (!target.getType().equals(source.getType())) throw new ModifyFormatException("@Provide field type mismatch: " + source.getName());
        int mask = Modifier.PUBLIC | Modifier.PRIVATE | Modifier.PROTECTED | Modifier.STATIC | Modifier.FINAL | Modifier.VOLATILE | Modifier.TRANSIENT;
        int targetModifiers = flagsOrEmpty(markers).apply(target.getModifiers());
        if ((targetModifiers & mask) != (source.getModifiers() & mask)) throw new ModifyFormatException("@Provide field modifiers mismatch: " + source.getName());
    }

    static void validateProvideMethod(Method source, Class<?> targetClass, MarkerFlags markers) {
        if (source == null || targetClass == null) throw new ModifyFormatException("invalid @Provide method");
        Method target;
        try {
            target = targetClass.getDeclaredMethod(source.getName(), source.getParameterTypes());
        } catch (NoSuchMethodException e) {
            try {
                target = targetClass.getMethod(source.getName(), source.getParameterTypes());
            } catch (NoSuchMethodException publicMiss) {
                throw new ModifyFormatException("@Provide method not found in target: " + targetClass.getName() + "." + source.getName());
            }
        }
        if (!target.getReturnType().equals(source.getReturnType())) throw new ModifyFormatException("@Provide method return type mismatch: " + source.getName());
        int mask = Modifier.PUBLIC | Modifier.PRIVATE | Modifier.PROTECTED | Modifier.STATIC | Modifier.FINAL | Modifier.ABSTRACT | Modifier.NATIVE | Modifier.SYNCHRONIZED;
        int targetModifiers = flagsOrEmpty(markers).apply(target.getModifiers());
        if ((targetModifiers & mask) != (source.getModifiers() & mask)) throw new ModifyFormatException("@Provide method modifiers mismatch: " + source.getName());
    }

    private static MarkerFlags flagsOrEmpty(MarkerFlags markers) {
        return markers == null ? MarkerFlags.EMPTY : markers;
    }

    private static void validateExtendMethod(Method source, Class<?> targetClass) {
        if (source == null || targetClass == null) throw new ModifyFormatException("invalid @Extend method");
        if (source.getName().equals("<init>") || source.getName().equals("<clinit>")) throw new ModifyFormatException("@Extend cannot be applied to constructors");
        try {
            targetClass.getDeclaredMethod(source.getName(), source.getParameterTypes());
            throw new ModifyFormatException("@Extend method already exists in target: " + source.getName());
        } catch (NoSuchMethodException expected) {
            // The target method must not already exist.
        }
        if (Modifier.isPublic(source.getModifiers())) {
            try {
                targetClass.getMethod(source.getName(), source.getParameterTypes());
                throw new ModifyFormatException("@Extend public method already exists in target: " + source.getName());
            } catch (NoSuchMethodException expected) {
                // Expected for a new public method.
            }
        }
    }

    static void validateExtendField(Field source, Class<?> targetClass) {
        if (source == null || targetClass == null) throw new ModifyFormatException("invalid @Extend field");
        try {
            targetClass.getDeclaredField(source.getName());
            throw new ModifyFormatException("@Extend field already exists in target: " + targetClass.getName() + "." + source.getName());
        } catch (NoSuchFieldException expected) {
            // The target field must not already exist.
        }
        if (Modifier.isPublic(source.getModifiers())) {
            try {
                targetClass.getField(source.getName());
                throw new ModifyFormatException("@Extend public field already exists in target: " + targetClass.getName() + "." + source.getName());
            } catch (NoSuchFieldException expected) {
                // Expected for a new public field.
            }
        }
    }

    static void validateExtendConstructor(Class<?> modifyClass, java.lang.reflect.Constructor<?> source, Class<?> targetClass) {
        if (source == null || targetClass == null || modifyClass == null) throw new ModifyFormatException("invalid @Constructor");
        if (targetClass.isInterface() || targetClass.isAnnotation() || targetClass.isEnum()) throw new ModifyFormatException("@Constructor target must be a normal class: " + targetClass.getName());

        Class<?> sourceSuperclass = modifyClass.getSuperclass();
        Class<?> targetSuperclass = targetClass.getSuperclass();
        String sourceSuperName = sourceSuperclass == null ? null : sourceSuperclass.getName();
        String targetSuperName = targetSuperclass == null ? null : targetSuperclass.getName();
        if (sourceSuperName == null || !sourceSuperName.equals(targetSuperName)) {
            throw new ModifyFormatException("@Constructor requires the modify class superclass (" + sourceSuperName + ") to match the target superclass (" + targetSuperName + "): " + modifyClass.getName());
        }

        String descriptor = DescriptorFormat.getConstructorDescriptor(source);
        try {
            targetClass.getDeclaredConstructor(source.getParameterTypes());
            throw new ModifyFormatException("constructor already exists in target: " + targetClass.getName() + ".<init>" + descriptor);
        } catch (NoSuchMethodException expected) {
            // The target constructor must not already exist.
        }
    }

    static void validateMarkerConstructor(java.lang.reflect.Constructor<?> source, Class<?> targetClass) {
        if (source == null || targetClass == null) throw new ModifyFormatException("invalid marker constructor");
        try {
            targetClass.getDeclaredConstructor(source.getParameterTypes());
        } catch (NoSuchMethodException e) {
            throw new ModifyFormatException("marker constructor not found in target: " + targetClass.getName() + ".<init>" + DescriptorFormat.getConstructorDescriptor(source));
        }
    }

}
