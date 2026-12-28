package io.byteops.internal.format.functional;

import io.byteops.internal.asm.ClassInfo;
import io.byteops.internal.asm.MethodInfo;
import io.byteops.internal.format.FunctionalModifier;
import io.byteops.internal.format.data.ProvideField;
import io.byteops.internal.format.data.ProvideMethod;
import io.byteops.internal.format.marker.MarkerFlags;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
public final class ExtendMethod implements FunctionalModifier {
    private final MethodInfo method;
    private final ExtendMethodProcessor processor;

    public ExtendMethod(MethodInfo method, ClassInfo targetClass, ProvideField[] provideFields, ProvideMethod[] provideMethods, ExtendField[] extendFields, ExtendMethod[] extendMethods) {
        this(method, targetClass, provideFields, provideMethods, extendFields, extendMethods, MarkerFlags.EMPTY);
    }

    public ExtendMethod(MethodInfo method, ClassInfo targetClass, ProvideField[] provideFields, ProvideMethod[] provideMethods, ExtendField[] extendFields, ExtendMethod[] extendMethods, MarkerFlags markers) {
        this.method = method;
        this.processor = new ExtendMethodProcessor(method, targetClass, provideFields, extendFields, provideMethods, markers);
    }

    public MethodInfo methodInfo() {
        return method;
    }

    public void updateMethodMap(ExtendMethod[] allUniqueMethods) {
        processor.registerExtendMethods(allUniqueMethods);
    }

    @Override
    public byte[] modify(byte[] classBytes) {
        return processor.apply(classBytes);
    }
}
