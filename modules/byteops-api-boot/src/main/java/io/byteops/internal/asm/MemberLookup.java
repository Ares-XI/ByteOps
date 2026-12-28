package io.byteops.internal.asm;

import org.jetbrains.annotations.ApiStatus;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Member lookups over {@link ClassInfo} that mirror the reflective ones used before:
 * {@code getDeclaredField} / {@code getField} and {@code getDeclaredMethod} / {@code getMethod}.
 * The hierarchy is walked through class bytes only, so no class is loaded.
 */
@ApiStatus.Internal
public final class MemberLookup {
    /** Resolves the metadata of a class by its internal name; returns {@code null} when bytes are unavailable. */
    public interface Resolver {
        ClassInfo resolve(String internalName);
    }

    public static FieldInfo findDeclaredField(ClassInfo owner, String name) {
        if (owner == null || name == null) return null;
        return owner.field(name);
    }

    /** Mirrors {@code Class.getField}: public field declared in the class, its superclasses or its interfaces. */
    public static FieldInfo findField(ClassInfo owner, String name, Resolver resolver) {
        if (owner == null || name == null) return null;
        for (ClassInfo current : hierarchy(owner, resolver)) {
            FieldInfo field = current.field(name);
            if (field != null && field.isPublic()) return field;
        }
        return null;
    }

    public static MethodInfo findDeclaredMethod(ClassInfo owner, String name, String desc) {
        if (owner == null || name == null || desc == null) return null;
        return owner.method(name, desc);
    }

    public static MethodInfo findDeclaredConstructor(ClassInfo owner, String desc) {
        return findDeclaredMethod(owner, "<init>", desc);
    }

    /**
     * Mirrors {@code Class.getDeclaredMethod(name, parameterTypes)}: the return type is not part of the lookup,
     * so the candidate is matched by name and parameter descriptors only.
     */
    public static MethodInfo findDeclaredMethodByParameters(ClassInfo owner, String name, String descriptor) {
        if (owner == null || name == null || descriptor == null) return null;
        for (MethodInfo method : owner.methods()) {
            if (!method.name().equals(name)) continue;
            if (sameParameters(method.desc(), descriptor)) return method;
        }
        return null;
    }

    /** Mirrors {@code Class.getMethod(name, parameterTypes)}: public method in the class hierarchy. */
    public static MethodInfo findMethodByParameters(ClassInfo owner, String name, String descriptor, Resolver resolver) {
        if (owner == null || name == null || descriptor == null) return null;
        for (ClassInfo current : hierarchy(owner, resolver)) {
            for (MethodInfo method : current.methods()) {
                if (!method.name().equals(name)) continue;
                if (!method.isPublic()) continue;
                if (sameParameters(method.desc(), descriptor)) return method;
            }
        }
        return null;
    }

    /** Mirrors {@code Class.getMethod}: public method declared in the class, its superclasses or its interfaces. */
    public static MethodInfo findMethod(ClassInfo owner, String name, String desc, Resolver resolver) {
        if (owner == null || name == null || desc == null) return null;
        for (ClassInfo current : hierarchy(owner, resolver)) {
            MethodInfo method = current.method(name, desc);
            if (method != null && method.isPublic()) return method;
        }
        return null;
    }

    /**
     * Mirrors {@code Class.isAssignableFrom} for interfaces: {@code true} when the type itself or one of its
     * superclasses/superinterfaces is the given interface.
     */
    public static boolean implementsInterface(ClassInfo type, String interfaceInternalName, Resolver resolver) {
        if (type == null || interfaceInternalName == null) return false;
        for (ClassInfo current : hierarchy(type, resolver)) {
            if (current.internalName().equals(interfaceInternalName)) return true;
        }
        return false;
    }

    /**
     * Walks the type, its superclass chain and then its interfaces (breadth-first, each class visited once).
     * Classes whose bytes are unavailable are skipped instead of failing the lookup.
     */
    public static Iterable<ClassInfo> hierarchy(ClassInfo owner, Resolver resolver) {
        List<ClassInfo> result = new ArrayList<>();
        if (owner == null) return result;

        Set<String> visited = new HashSet<>();
        Deque<ClassInfo> queue = new ArrayDeque<>();
        queue.add(owner);
        visited.add(owner.internalName());

        while (!queue.isEmpty()) {
            ClassInfo current = queue.removeFirst();
            result.add(current);

            String superName = current.superName();
            if (superName != null && visited.add(superName)) {
                ClassInfo parent = resolver.resolve(superName);
                if (parent != null) queue.addLast(parent);
            }
            for (String interfaceName : current.interfaces()) {
                if (!visited.add(interfaceName)) continue;
                ClassInfo parent = resolver.resolve(interfaceName);
                if (parent != null) queue.addLast(parent);
            }
        }
        return result;
    }

    private static boolean sameParameters(String left, String right) {
        int end = left.indexOf(')');
        if (end <= 0) return false;
        return right.length() > end && left.regionMatches(0, right, 0, end + 1);
    }

    private MemberLookup() {}
}
