package io.byteops.internal.asm;

import org.jetbrains.annotations.ApiStatus;
import org.objectweb.asm.Opcodes;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Class metadata read from bytecode. Replaces {@link java.lang.Class} in the modify pipeline so parsing never
 * loads the class it inspects: the parser only needs the name, the access flags, the superclass, the interfaces
 * and the declared members.
 */
@ApiStatus.Internal
public final class ClassInfo implements Annotated {
    private final String internalName;
    private final int access;
    private final String superName;
    private final List<String> interfaces;
    private final List<FieldInfo> fields;
    private final List<MethodInfo> methods;
    private final Map<String, AnnotationData> annotations;

    public ClassInfo(String internalName, int access, String superName, List<String> interfaces,
                     List<FieldInfo> fields, List<MethodInfo> methods, Map<String, AnnotationData> annotations) {
        this.internalName = internalName;
        this.access = access;
        this.superName = superName;
        this.interfaces = interfaces == null || interfaces.isEmpty()
                ? Collections.<String>emptyList()
                : Collections.unmodifiableList(new ArrayList<>(interfaces));
        this.fields = fields == null || fields.isEmpty()
                ? Collections.<FieldInfo>emptyList()
                : Collections.unmodifiableList(new ArrayList<>(fields));
        this.methods = methods == null || methods.isEmpty()
                ? Collections.<MethodInfo>emptyList()
                : Collections.unmodifiableList(new ArrayList<>(methods));
        this.annotations = annotations == null || annotations.isEmpty()
                ? Collections.<String, AnnotationData>emptyMap()
                : Collections.unmodifiableMap(new LinkedHashMap<>(annotations));
    }

    /** Internal name, e.g. {@code org/bukkit/util/Vector}. */
    public String internalName() {
        return internalName;
    }

    /** Binary name, e.g. {@code org.bukkit.util.Vector}. */
    public String binaryName() {
        return internalName.replace('/', '.');
    }

    public String packageName() {
        int index = internalName.lastIndexOf('/');
        return index < 0 ? "" : internalName.substring(0, index).replace('/', '.');
    }

    public int access() {
        return access;
    }

    /** Internal name of the superclass, {@code null} for {@code java/lang/Object} and interfaces. */
    public String superName() {
        return superName;
    }

    public List<String> interfaces() {
        return interfaces;
    }

    public List<FieldInfo> fields() {
        return fields;
    }

    public List<MethodInfo> methods() {
        return methods;
    }

    public FieldInfo field(String name) {
        for (FieldInfo field : fields) if (field.name().equals(name)) return field;
        return null;
    }

    public MethodInfo method(String name, String desc) {
        for (MethodInfo method : methods) if (method.name().equals(name) && method.desc().equals(desc)) return method;
        return null;
    }

    public List<MethodInfo> constructors() {
        List<MethodInfo> result = new ArrayList<>();
        for (MethodInfo method : methods) if (method.isConstructor()) result.add(method);
        return result;
    }

    public boolean isInterface() {
        return (access & Opcodes.ACC_INTERFACE) != 0;
    }

    public boolean isAbstract() {
        return (access & Opcodes.ACC_ABSTRACT) != 0;
    }

    public boolean isAnnotation() {
        return (access & Opcodes.ACC_ANNOTATION) != 0;
    }

    public boolean isEnum() {
        return (access & Opcodes.ACC_ENUM) != 0;
    }

    public boolean isPublic() {
        return (access & Opcodes.ACC_PUBLIC) != 0;
    }

    @Override
    public AnnotationData annotation(String descriptor) {
        return annotations.get(descriptor);
    }

    @Override
    public String toString() {
        return internalName;
    }
}
