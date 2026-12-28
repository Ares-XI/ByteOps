package io.byteops.internal.asm;

import org.jetbrains.annotations.ApiStatus;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Method or constructor read from bytecode. Constructors are the methods named {@code <init>}.
 * Replaces {@link java.lang.reflect.Method} / {@link java.lang.reflect.Constructor} in the modify pipeline.
 */
@ApiStatus.Internal
public final class MethodInfo implements Annotated {
    private final String owner;
    private final String name;
    private final String desc;
    private final int access;
    private final Map<String, AnnotationData> annotations;
    private final List<ParameterInfo> parameters;

    public MethodInfo(String owner, String name, String desc, int access, Map<String, AnnotationData> annotations, List<ParameterInfo> parameters) {
        this.owner = owner;
        this.name = name;
        this.desc = desc;
        this.access = access;
        this.annotations = annotations == null || annotations.isEmpty()
                ? Collections.<String, AnnotationData>emptyMap()
                : Collections.unmodifiableMap(new LinkedHashMap<>(annotations));
        this.parameters = parameters == null || parameters.isEmpty()
                ? Collections.<ParameterInfo>emptyList()
                : Collections.unmodifiableList(new ArrayList<>(parameters));
    }

    public String owner() {
        return owner;
    }

    public String name() {
        return name;
    }

    public String desc() {
        return desc;
    }

    public int access() {
        return access;
    }

    public List<ParameterInfo> parameters() {
        return parameters;
    }

    public boolean isConstructor() {
        return "<init>".equals(name);
    }

    public boolean isPublic() {
        return (access & Opcodes.ACC_PUBLIC) != 0;
    }

    public boolean isStatic() {
        return (access & Opcodes.ACC_STATIC) != 0;
    }

    public boolean isAbstract() {
        return (access & Opcodes.ACC_ABSTRACT) != 0;
    }

    public boolean isNative() {
        return (access & Opcodes.ACC_NATIVE) != 0;
    }

    public String returnDesc() {
        return Type.getReturnType(desc).getDescriptor();
    }

    @Override
    public AnnotationData annotation(String descriptor) {
        return annotations.get(descriptor);
    }

    @Override
    public String toString() {
        return owner + "." + name + desc;
    }
}
