package io.byteops.internal.format.functional;

import io.byteops.internal.format.FunctionalModifier;
import io.byteops.internal.format.data.ProvideField;
import io.byteops.internal.format.data.ProvideMethod;
import org.jetbrains.annotations.ApiStatus;

import java.lang.reflect.Method;

@ApiStatus.Internal
public final class ExtendMethod implements FunctionalModifier {
    private final Method method;
    private final ExtendMethodProcessor processor;

    public ExtendMethod(Method method, Class<?> targetClass, ProvideField[] provideFields, ProvideMethod[] provideMethods, ExtendField[] extendFields, ExtendMethod[] extendMethods) {
        this.method = method;
        this.processor = new ExtendMethodProcessor(method, targetClass, provideFields, extendFields, provideMethods);
    }

    public Method getMethod() {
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