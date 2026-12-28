package io.byteops.internal.format;

import io.byteops.internal.asm.AnnotationData;
import io.byteops.internal.asm.ClassInfo;
import io.byteops.internal.asm.FieldInfo;
import io.byteops.internal.asm.MethodInfo;
import io.byteops.internal.exceptions.ModifyFormatException;
import io.byteops.internal.format.data.ProvideField;
import io.byteops.internal.format.data.ProvideMethod;
import io.byteops.internal.format.functional.ExtendConstructor;
import io.byteops.internal.format.functional.ExtendField;
import io.byteops.internal.format.functional.ExtendMethod;
import io.byteops.internal.format.functional.InterfaceImplementation;
import io.byteops.internal.format.functional.inject.Injector;
import io.byteops.internal.format.marker.MarkerFlags;
import io.byteops.internal.format.marker.MarkerModifier;
import io.byteops.internal.format.marker.MarkerResolver;
import io.byteops.internal.format.marker.MarkerTarget;
import io.byteops.internal.format.validation.ModifyValidator;
import io.byteops.internal.instrumentation.AsmClassParser;
import org.jetbrains.annotations.ApiStatus;
import org.objectweb.asm.Type;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Builds a {@link ModifyClass} out of the metadata of a {@code @Modify} class: it reads annotations, markers,
 * members and their relations with the target from bytecode only. The {@code @Modify} class itself is never
 * loaded, so its static initializer does not run and the target does not have to be on the class path.
 *
 * <p>Errors are reported one by one and only the offending element is skipped, exactly like the parser did
 * before: the caller decides where the report goes.
 */
@ApiStatus.Internal
public final class ModifyClassBuilder {
    public interface ErrorReporter {
        void report(Throwable error);
    }

    private final AsmClassParser parser;
    private final ErrorReporter reporter;

    public ModifyClassBuilder(AsmClassParser parser, ErrorReporter reporter) {
        this.parser = parser;
        this.reporter = reporter;
    }

    public ModifyClass build(ClassInfo modifyClass, Predicate<String> registeredTargets) {
        if (modifyClass == null) return null;
        if (modifyClass.isAnnotation() || modifyClass.isInterface() || modifyClass.isEnum()) {
            report(new ModifyFormatException("@Modify class must be abstract"));
            return null;
        }
        if (!modifyClass.isAbstract()) {
            report(new ModifyFormatException("@Modify class must be abstract"));
            return null;
        }
        AnnotationData modifyAnnotation = modifyClass.annotation(ModifyAnnotations.MODIFY);
        if (modifyAnnotation == null) {
            report(new ModifyFormatException("class must be annotated by @Modify"));
            return null;
        }

        Type targetType = modifyAnnotation.type("value");
        if (targetType == null) {
            report(new ModifyFormatException("@Modify target is null"));
            return null;
        }
        if (targetType.getSort() != Type.OBJECT) {
            report(new ModifyFormatException("@Modify target must be a class: " + targetType.getDescriptor()));
            return null;
        }

        ClassInfo target;
        try {
            target = parser.resolveOrThrow(targetType.getInternalName(), "@Modify target");
        } catch (Throwable t) {
            report(t);
            return null;
        }
        if (registeredTargets != null && registeredTargets.test(target.internalName())) {
            report(new ModifyFormatException("target class is already registered: " + target.binaryName()));
            return null;
        }

        return parseMembers(modifyClass, target);
    }

    private void report(Throwable error) {
        if (error != null && reporter != null) reporter.report(error);
    }

    private ModifyClass parseMembers(ClassInfo modifyClass, ClassInfo target) {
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
            report(t);
            return null;
        }
        if (!classMarkers.isEmpty()) markerTargets.add(MarkerTarget.ofClass(classMarkers));

        List<MethodInfo> tempExtendMethods = new ArrayList<>();
        List<MethodInfo> tempInjectMethods = new ArrayList<>();
        List<MethodInfo> tempConstructors = new ArrayList<>();
        Map<MethodInfo, MarkerFlags> extendMethodMarkers = new LinkedHashMap<>();

        for (String interfaceName : modifyClass.interfaces()) {
            ClassInfo interfaceClass = parser.resolve(interfaceName);
            if (interfaceClass == null) {
                report(new ModifyFormatException("interface bytecode not found: " + interfaceName.replace('/', '.')));
                continue;
            }
            try {
                interfaceImplementationList.add(new InterfaceImplementation(target, interfaceClass));
            } catch (Throwable t) {
                report(t);
            }
        }

        for (FieldInfo field : modifyClass.fields()) {
            boolean provide = field.hasAnnotation(ModifyAnnotations.PROVIDE);
            boolean extend = field.hasAnnotation(ModifyAnnotations.EXTEND);
            if (provide && extend) {
                report(new ModifyFormatException("field cannot be annotated by @Provide and @Extend"));
                continue;
            }

            MarkerFlags fieldMarkers;
            try {
                fieldMarkers = MarkerResolver.resolve(field);
            } catch (Throwable t) {
                report(t);
                continue;
            }

            if (!provide && !extend && !fieldMarkers.isEmpty()) {
                report(new ModifyFormatException("markers on field " + field.name() + " require @Provide or @Extend"));
                continue;
            }

            if (provide) {
                try {
                    ModifyValidator.validateProvideField(field, target);
                    provideFields.add(new ProvideField(field, fieldMarkers));
                    if (!fieldMarkers.isEmpty()) markerTargets.add(MarkerTarget.ofField(field.name(), field.desc(), fieldMarkers));
                } catch (Throwable t) {
                    report(t);
                }
            }
            if (extend) {
                try {
                    ModifyValidator.validateExtendField(field, target);
                    extendFields.add(new ExtendField(field, target, fieldMarkers));
                } catch (Throwable t) {
                    report(t);
                }
            }
        }

        for (MethodInfo method : modifyClass.methods()) {
            if (method.isConstructor() || "<clinit>".equals(method.name())) continue;
            boolean provide = method.hasAnnotation(ModifyAnnotations.PROVIDE);
            boolean extend = method.hasAnnotation(ModifyAnnotations.EXTEND);
            boolean inject = method.hasAnnotation(ModifyAnnotations.INJECT);
            if (provide && extend) {
                report(new ModifyFormatException("method cannot be annotated by @Provide and @Extend"));
                continue;
            }
            if (provide && inject) {
                report(new ModifyFormatException("method cannot be annotated by @Provide and @Inject"));
                continue;
            }
            if (extend && inject) {
                report(new ModifyFormatException("method cannot be annotated by @Extend and @Inject"));
                continue;
            }

            MarkerFlags methodMarkers;
            try {
                methodMarkers = MarkerResolver.resolve(method);
            } catch (Throwable t) {
                report(t);
                continue;
            }

            if (inject && !methodMarkers.isEmpty()) {
                report(new ModifyFormatException("markers cannot be applied to @Inject method " + method.name()));
                continue;
            }
            if (!provide && !extend && !inject && !methodMarkers.isEmpty()) {
                report(new ModifyFormatException("markers on method " + method.name() + " require @Provide or @Extend"));
                continue;
            }

            if (provide) {
                try {
                    ModifyValidator.validateProvideMethod(method, target);
                    provideMethods.add(new ProvideMethod(method, methodMarkers));
                    if (!methodMarkers.isEmpty()) markerTargets.add(MarkerTarget.ofMethod(method.name(), method.desc(), methodMarkers));
                } catch (Throwable t) {
                    report(t);
                }
            }
            if (extend) {
                if (method.isAbstract() || method.isNative()) {
                    report(new ModifyFormatException("@Extend method cannot be abstract/native"));
                    continue;
                }
                String extendKey = method.name() + ":" + method.desc();
                if (!extendMethodKeys.add(extendKey)) {
                    report(new ModifyFormatException("duplicate @Extend method: " + extendKey));
                    continue;
                }
                try {
                    ModifyValidator.validateExtendMethod(method, target);
                } catch (Throwable t) {
                    report(t);
                    continue;
                }
                tempExtendMethods.add(method);
                extendMethodMarkers.put(method, methodMarkers);
            }
            if (inject) {
                if (!ModifyAnnotations.INJECT_RESULT.equals(method.returnDesc())) {
                    report(new ModifyFormatException("method must return InjectResult: " + method.returnDesc() + ", " + ModifyAnnotations.INJECT_RESULT));
                    continue;
                }
                tempInjectMethods.add(method);
            }
        }

        for (MethodInfo constructor : modifyClass.constructors()) {
            boolean addConstructor = constructor.hasAnnotation(ModifyAnnotations.CONSTRUCTOR);

            MarkerFlags constructorMarkers;
            try {
                constructorMarkers = MarkerResolver.resolve(constructor);
            } catch (Throwable t) {
                report(t);
                continue;
            }

            if (addConstructor) {
                if (!constructorMarkers.isEmpty()) {
                    report(new ModifyFormatException("markers cannot be applied to @Constructor " + constructor));
                    continue;
                }
                if (constructor.isAbstract() || constructor.isNative()) {
                    report(new ModifyFormatException("@Constructor cannot be abstract/native: " + constructor));
                    continue;
                }
                String constructorKey = "<init>" + constructor.desc();
                if (!constructorKeys.add(constructorKey)) {
                    report(new ModifyFormatException("duplicate @Constructor: " + constructorKey));
                    continue;
                }
                try {
                    ModifyValidator.validateExtendConstructor(modifyClass, constructor, target);
                } catch (Throwable t) {
                    report(t);
                    continue;
                }
                tempConstructors.add(constructor);
                continue;
            }

            if (constructorMarkers.isEmpty()) continue;
            if (!constructor.hasAnnotation(ModifyAnnotations.VISIBLE) || constructor.hasAnnotation(ModifyAnnotations.MUTABLE)) {
                report(new ModifyFormatException("only @Visible can be applied to a constructor: " + constructor));
                continue;
            }
            try {
                ModifyValidator.validateMarkerConstructor(constructor, target);
                markerTargets.add(MarkerTarget.ofMethod("<init>", constructor.desc(), constructorMarkers));
            } catch (Throwable t) {
                report(t);
            }
        }

        ProvideField[] provideFieldArray = provideFields.toArray(new ProvideField[0]);
        ProvideMethod[] provideMethodArray = provideMethods.toArray(new ProvideMethod[0]);
        ExtendField[] extendFieldArray = extendFields.toArray(new ExtendField[0]);

        for (MethodInfo method : tempExtendMethods) {
            try {
                extendMethods.add(new ExtendMethod(method, target, provideFieldArray, provideMethodArray, extendFieldArray, new ExtendMethod[0], extendMethodMarkers.get(method)));
            } catch (Throwable t) {
                report(t);
            }
        }
        for (ExtendMethod um : extendMethods) {
            try {
                um.updateMethodMap(extendMethods.toArray(new ExtendMethod[0]));
            } catch (Throwable t) {
                report(t);
            }
        }
        for (MethodInfo constructor : tempConstructors) {
            try {
                extendConstructors.add(new ExtendConstructor(constructor, target, provideFieldArray, provideMethodArray, extendFieldArray, extendMethods.toArray(new ExtendMethod[0])));
            } catch (Throwable t) {
                report(t);
            }
        }
        for (ExtendConstructor constructor : extendConstructors) {
            try {
                constructor.updateConstructorMap(extendConstructors.toArray(new ExtendConstructor[0]));
            } catch (Throwable t) {
                report(t);
            }
        }
        for (MethodInfo method : tempInjectMethods) {
            try {
                injectMethodsList.add(new Injector(method, target, provideFieldArray, extendFieldArray, provideMethodArray, extendMethods.toArray(new ExtendMethod[0])));
            } catch (Throwable t) {
                report(t);
            }
        }

        return new ModifyClass(
                modifyClass.internalName(),
                target,
                provideFieldArray,
                extendFieldArray,
                provideMethodArray,
                extendMethods.toArray(new ExtendMethod[0]),
                extendConstructors.toArray(new ExtendConstructor[0]),
                injectMethodsList.toArray(new Injector[0]),
                interfaceImplementationList.toArray(new InterfaceImplementation[0]),
                new MarkerModifier(markerTargets)
        );
    }
}
