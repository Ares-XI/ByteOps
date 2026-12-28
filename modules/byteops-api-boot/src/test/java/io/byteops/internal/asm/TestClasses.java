package io.byteops.internal.asm;

import org.objectweb.asm.Type;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.List;

/**
 * Test helper: reads metadata of already compiled fixtures straight from their class files, without loading
 * anything that is not loaded already and without using reflection on the fixture members.
 */
public final class TestClasses {
    public static ClassInfo info(Class<?> type) {
        return ClassInfoReader.read(bytes(type));
    }

    /** Internal name of the class, the form {@link ClassInfo} objects use. */
    public static String name(Class<?> type) {
        return type.getName().replace('.', '/');
    }

    public static FieldInfo field(Class<?> type, String name) {
        FieldInfo field = info(type).field(name);
        if (field == null) throw new IllegalArgumentException("no field " + name + " in " + type.getName());
        return field;
    }

    public static MethodInfo method(Class<?> type, String name, Class<?>... parameters) {
        for (MethodInfo method : info(type).methods()) {
            if (!method.name().equals(name)) continue;
            if (matchesParameters(method, parameters)) return method;
        }
        throw new IllegalArgumentException("no method " + name + describe(parameters) + " in " + type.getName());
    }

    public static MethodInfo constructor(Class<?> type, Class<?>... parameters) {
        for (MethodInfo method : info(type).constructors()) {
            if (matchesParameters(method, parameters)) return method;
        }
        throw new IllegalArgumentException("no constructor" + describe(parameters) + " in " + type.getName());
    }

    public static String descriptor(Class<?> type) {
        if (type == boolean.class) return "Z";
        if (type == byte.class) return "B";
        if (type == char.class) return "C";
        if (type == short.class) return "S";
        if (type == int.class) return "I";
        if (type == long.class) return "J";
        if (type == float.class) return "F";
        if (type == double.class) return "D";
        if (type == void.class) return "V";
        if (type.isArray()) return "[" + descriptor(type.getComponentType());
        return "L" + type.getName().replace('.', '/') + ";";
    }

    private static boolean matchesParameters(MethodInfo method, Class<?>[] parameters) {
        Type[] argumentTypes = Type.getArgumentTypes(method.desc());
        if (argumentTypes.length != parameters.length) return false;
        for (int i = 0; i < parameters.length; i++) {
            if (!argumentTypes[i].getDescriptor().equals(descriptor(parameters[i]))) return false;
        }
        return true;
    }

    private static String describe(Class<?>[] parameters) {
        StringBuilder builder = new StringBuilder("(");
        for (Class<?> parameter : parameters) builder.append(parameter.getSimpleName()).append(',');
        return builder.append(')').toString();
    }

    private static byte[] bytes(Class<?> type) {
        String resource = "/" + type.getName().replace('.', '/') + ".class";
        try (InputStream is = type.getResourceAsStream(resource)) {
            if (is == null) throw new IllegalArgumentException("no class file for " + type.getName());
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] data = new byte[4096];
            int read;
            while ((read = is.read(data, 0, data.length)) != -1) buffer.write(data, 0, read);
            return buffer.toByteArray();
        } catch (java.io.IOException e) {
            throw new IllegalStateException("cannot read class file for " + type.getName(), e);
        }
    }

    /** Names of the annotations attached to the element, for compact assertions. */
    private TestClasses() {}
}
