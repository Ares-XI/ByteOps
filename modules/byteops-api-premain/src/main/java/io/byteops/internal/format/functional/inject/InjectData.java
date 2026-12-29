package io.byteops.internal.format.functional.inject;

import io.byteops.internal.asm.AnnotationData;
import io.byteops.internal.asm.MethodInfo;
import io.byteops.internal.exceptions.ModifyFormatException;
import io.byteops.internal.format.ModifyAnnotations;
import io.byteops.modify.util.At;
import org.jetbrains.annotations.ApiStatus;
import org.objectweb.asm.Type;

@ApiStatus.Internal
public final class InjectData {
    private final String method;
    private final String descriptor;
    private final At at;
    private final int priority;
    private final int index;

    private InjectData(String method, String descriptor, At at, int priority, int index) {
        this.method = method;
        this.descriptor = descriptor;
        this.at = at;
        this.priority = priority;
        this.index = index;
    }

    public static InjectData parse(MethodInfo source) {
        AnnotationData inject = source == null ? null : source.annotation(ModifyAnnotations.INJECT);
        if (inject == null) return null;

        AnnotationData reference = inject.nested("method");
        String targetName = reference == null ? null : reference.string("method", null);
        if (targetName == null || targetName.isEmpty()) throw new ModifyFormatException("@Inject requires a method reference: " + source);

        String atName = inject.enumName("at", null);
        At at;
        try {
            if (atName == null) throw new IllegalArgumentException("missing");
            at = At.valueOf(atName);
        } catch (IllegalArgumentException e) {
            throw new ModifyFormatException("unknown injection point " + atName + " in " + source);
        }

        return new InjectData(targetName, descriptor(reference), at, inject.integer("priority", 0), inject.integer("index", 0));
    }

    private static String descriptor(AnnotationData reference) {
        StringBuilder desc = new StringBuilder("(");
        for (Object parameter : reference.array("parameters")) {
            if (!(parameter instanceof Type)) throw new ModifyFormatException("@MethodReference parameter must be a class literal");
            desc.append(((Type) parameter).getDescriptor());
        }
        desc.append(')');
        Type result = reference.type("result");
        desc.append(result == null ? "V" : result.getDescriptor());
        return desc.toString();
    }

    public String method() {
        return method;
    }

    public String descriptor() {
        return descriptor;
    }

    public At at() {
        return at;
    }

    public int priority() {
        return priority;
    }

    public int index() {
        return index;
    }
}
