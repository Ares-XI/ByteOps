package io.byteops.internal.asm;

import org.jetbrains.annotations.ApiStatus;
import org.objectweb.asm.Opcodes;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Field read from bytecode. Replaces {@link java.lang.reflect.Field} in the modify pipeline: the parser only
 * needs the declaring class, the name, the descriptor and the access flags.
 */
@ApiStatus.Internal
public final class FieldInfo implements Annotated {
    private final String owner;
    private final String name;
    private final String desc;
    private final int access;
    private final Map<String, AnnotationData> annotations;

    public FieldInfo(String owner, String name, String desc, int access, Map<String, AnnotationData> annotations) {
        this.owner = owner;
        this.name = name;
        this.desc = desc;
        this.access = access;
        this.annotations = annotations == null || annotations.isEmpty()
                ? Collections.<String, AnnotationData>emptyMap()
                : Collections.unmodifiableMap(new LinkedHashMap<>(annotations));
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

    public boolean isPublic() {
        return (access & Opcodes.ACC_PUBLIC) != 0;
    }

    public boolean isStatic() {
        return (access & Opcodes.ACC_STATIC) != 0;
    }

    public boolean isFinal() {
        return (access & Opcodes.ACC_FINAL) != 0;
    }

    @Override
    public AnnotationData annotation(String descriptor) {
        return annotations.get(descriptor);
    }

    @Override
    public String toString() {
        return owner + "." + name + ":" + desc;
    }
}
