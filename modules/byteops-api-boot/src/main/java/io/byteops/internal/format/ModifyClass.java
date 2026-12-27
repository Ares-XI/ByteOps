package io.byteops.internal.format;

import io.byteops.internal.format.data.ProvideField;
import io.byteops.internal.format.data.ProvideMethod;
import io.byteops.internal.format.functional.inject.Injector;
import io.byteops.internal.format.functional.InterfaceImplementation;
import io.byteops.internal.format.functional.ExtendConstructor;
import io.byteops.internal.format.functional.ExtendField;
import io.byteops.internal.format.functional.ExtendMethod;
import io.byteops.internal.format.marker.MarkerModifier;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
public final class ModifyClass {
    private final Class<?> modifyClass;
    private final Class<?> targetClass;
    private final ProvideField[] provideFields;
    private final ExtendField[] extendFields;
    private final ProvideMethod[] provideMethods;
    private final ExtendMethod[] extendMethods;
    private final ExtendConstructor[] extendConstructors;
    private final Injector[] injectMethods;
    private final InterfaceImplementation[] implementations;
    private final MarkerModifier markers;

    public ModifyClass(
            Class<?> modifyClass,
            Class<?> targetClass,
            ProvideField[] provideFields,
            ExtendField[] extendFields,
            ProvideMethod[] provideMethods,
            ExtendMethod[] extendMethods,
            ExtendConstructor[] extendConstructors,
            Injector[] injectMethods,
            InterfaceImplementation[] interfaceImplementations,
            MarkerModifier markers
    ) {
        this.modifyClass = modifyClass;
        this.targetClass = targetClass;
        this.provideFields = provideFields;
        this.extendFields = extendFields;
        this.provideMethods = provideMethods;
        this.extendMethods = extendMethods;
        this.extendConstructors = extendConstructors == null ? new ExtendConstructor[0] : extendConstructors;
        this.injectMethods = injectMethods;
        this.implementations = interfaceImplementations;
        this.markers = markers == null ? MarkerModifier.EMPTY : markers;
    }

    public Class<?> getModifyClass() {
        return modifyClass;
    }

    public Class<?> getTargetClass() {
        return targetClass;
    }

    public ProvideField[] getProvideFields() {
        return provideFields;
    }

    public ExtendField[] getExtendFields() {
        return extendFields;
    }

    public ProvideMethod[] getProvideMethods() {
        return provideMethods;
    }

    public ExtendMethod[] getExtendMethods() {
        return extendMethods;
    }

    public ExtendConstructor[] getExtendConstructors() {
        return extendConstructors;
    }

    public Injector[] getInjectors() {
        return injectMethods;
    }

    public InterfaceImplementation[] getImplementations() {
        return implementations;
    }

    public MarkerModifier getMarkers() {
        return markers;
    }
}
