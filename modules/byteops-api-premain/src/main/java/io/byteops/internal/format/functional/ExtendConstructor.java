package io.byteops.internal.format.functional;

import io.byteops.internal.asm.ClassInfo;
import io.byteops.internal.asm.MethodInfo;
import io.byteops.internal.format.FunctionalModifier;
import io.byteops.internal.format.data.ProvideField;
import io.byteops.internal.format.data.ProvideMethod;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
public final class ExtendConstructor implements FunctionalModifier {
    private final MethodInfo constructor;
    private final ExtendMethodProcessor processor;

    public ExtendConstructor(MethodInfo constructor, ClassInfo targetClass, ProvideField[] provideFields, ProvideMethod[] provideMethods, ExtendField[] extendFields, ExtendMethod[] extendMethods) {
        this.constructor = constructor;
        this.processor = new ExtendMethodProcessor(constructor, targetClass, provideFields, extendFields, provideMethods, null);
        this.processor.registerExtendMethods(extendMethods);
    }

    public MethodInfo constructorInfo() {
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
