package io.byteops.internal.format.functional;

import io.byteops.internal.format.FunctionalModifier;
import io.byteops.internal.format.data.ProvideField;
import io.byteops.internal.format.data.ProvideMethod;
import io.byteops.internal.format.marker.MarkerFlags;
import org.jetbrains.annotations.ApiStatus;

import java.lang.reflect.Constructor;

@ApiStatus.Internal
public final class ExtendConstructor implements FunctionalModifier {
    private final Constructor<?> constructor;
    private final ExtendMethodProcessor processor;

    public ExtendConstructor(Constructor<?> constructor, Class<?> targetClass, ProvideField[] provideFields, ProvideMethod[] provideMethods, ExtendField[] extendFields, ExtendMethod[] extendMethods) {
        this.constructor = constructor;
        this.processor = new ExtendMethodProcessor(constructor, targetClass, provideFields, extendFields, provideMethods, MarkerFlags.EMPTY);
        this.processor.registerExtendMethods(extendMethods);
    }

    public Constructor<?> getConstructor() {
        return constructor;
    }

    public void updateConstructorMap(ExtendConstructor[] allConstructors) {
        processor.registerConstructors(allConstructors);
    }

    @Override
    public byte[] modify(byte[] classBytes) {
        return processor.apply(classBytes);
    }
}
