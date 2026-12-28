package io.byteops.internal.format;

import io.byteops.internal.asm.ClassInfo;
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
    private final String modifyClassName;
    private final ClassInfo target;
    private final ProvideField[] provideFields;
    private final ExtendField[] extendFields;
    private final ProvideMethod[] provideMethods;
    private final ExtendMethod[] extendMethods;
    private final ExtendConstructor[] extendConstructors;
    private final Injector[] injectMethods;
    private final InterfaceImplementation[] implementations;
    private final MarkerModifier markers;

    public ModifyClass(
            String modifyClassName,
            ClassInfo target,
            ProvideField[] provideFields,
            ExtendField[] extendFields,
            ProvideMethod[] provideMethods,
            ExtendMethod[] extendMethods,
            ExtendConstructor[] extendConstructors,
            Injector[] injectMethods,
            InterfaceImplementation[] interfaceImplementations,
            MarkerModifier markers
    ) {
        this.modifyClassName = modifyClassName;
        this.target = target;
        this.provideFields = provideFields;
        this.extendFields = extendFields;
        this.provideMethods = provideMethods;
        this.extendMethods = extendMethods;
        this.extendConstructors = extendConstructors == null ? new ExtendConstructor[0] : extendConstructors;
        this.injectMethods = injectMethods;
        this.implementations = interfaceImplementations;
        this.markers = markers == null ? MarkerModifier.EMPTY : markers;
    }

    /** Internal name of the {@code @Modify} class, e.g. {@code ru/dark/VectorModify}. */
    public String getModifyClassName() {
        return modifyClassName;
    }

    /** Metadata of the target class, parsed from bytecode. */
    public ClassInfo getTarget() {
        return target;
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
