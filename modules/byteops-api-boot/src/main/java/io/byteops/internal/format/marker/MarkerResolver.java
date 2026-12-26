package io.byteops.internal.format.marker;

import io.byteops.internal.exceptions.ModifyFormatException;
import io.byteops.internal.exceptions.ModifyInternalException;
import org.jetbrains.annotations.ApiStatus;
import org.objectweb.asm.Opcodes;

import java.lang.annotation.Annotation;
import java.lang.annotation.ElementType;
import java.lang.annotation.Target;
import java.lang.reflect.AnnotatedElement;
import java.lang.reflect.Member;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Turns marker annotations of {@code io.byteops.modify.markers.add} and
 * {@code io.byteops.modify.markers.remove} into {@link MarkerFlags}.
 *
 * <p>{@code markers.add.Final} requires {@code ACC_FINAL}, {@code markers.remove.NonFinal} forbids
 * it, so a marker name is resolved by converting the class simple name into an {@link Opcodes}
 * constant: {@code NonSynchronized -> ACC_SYNCHRONIZED}, {@code NonEnum -> ACC_ENUM}. New
 * annotations in these packages work without changes here.
 *
 * <p>Only {@code add} and {@code remove} of the same flag is a conflict: {@code @Final} on an
 * already final member, or {@code @NonFinal} on an already non-final one, is a no-op.
 */
@ApiStatus.Internal
public final class MarkerResolver {
    private static final String ADD_PACKAGE = "io.byteops.modify.markers.add.";
    private static final String REMOVE_PACKAGE = "io.byteops.modify.markers.remove.";
    private static final String REMOVE_PREFIX = "Non";

    private static final Map<String, Integer> FLAG_CACHE = new ConcurrentHashMap<>();

    private static final Set<String> BLOCKED_CONSTANTS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "ACC_MODULE", "ACC_INTERFACE", "ACC_ANNOTATION", "ACC_RECORD", "ACC_SUPER", "ACC_DEPRECATED"
    )));

    private MarkerResolver() {}

    /**
     * Resolves all markers of the element that are applicable to the given member kind.
     *
     * @throws ModifyFormatException if a marker is unknown, is not applicable to the member kind or
     *                               combines add and remove of the same flag
     */
    public static MarkerFlags resolve(AnnotatedElement element, MemberKind kind) {
        if (element == null || kind == null) return MarkerFlags.EMPTY;

        int add = 0;
        int remove = 0;
        String addSource = null;
        String removeSource = null;

        for (Annotation annotation : element.getAnnotations()) {
            Class<? extends Annotation> marker = annotation.annotationType();
            String markerName = marker.getName();

            boolean addMode;
            if (markerName.startsWith(ADD_PACKAGE)) addMode = true;
            else if (markerName.startsWith(REMOVE_PACKAGE)) addMode = false;
            else continue;

            int flag = flagOf(marker, addMode);
            validateTarget(marker, kind);
            validateAllowedFlag(marker, kind, flag);

            String source = "@" + marker.getSimpleName();
            if (addMode) {
                if ((remove & flag) != 0) throw conflict(element, kind, source, removeSource);
                add |= flag;
                addSource = source;
            } else {
                if ((add & flag) != 0) throw conflict(element, kind, addSource, source);
                remove |= flag;
                removeSource = source;
            }
        }

        if (add == 0 && remove == 0) return MarkerFlags.EMPTY;
        return new MarkerFlags(add, remove);
    }

    /**
     * Rejects access combinations the JVM cannot load, so a marker fails the whole {@code @Modify}
     * class instead of producing an unusable class file.
     */
    public static void validateAccess(MemberKind kind, int access, String owner) {
        if (kind == MemberKind.FIELD) {
            if ((access & Opcodes.ACC_FINAL) != 0 && (access & Opcodes.ACC_VOLATILE) != 0) {
                throw new ModifyFormatException("field cannot be both final and volatile: " + owner);
            }
            return;
        }

        if ((access & Opcodes.ACC_FINAL) != 0 && (access & Opcodes.ACC_ABSTRACT) != 0) {
            throw new ModifyFormatException(kind.displayName() + " cannot be both final and abstract: " + owner);
        }
        if (kind == MemberKind.METHOD && (access & Opcodes.ACC_ABSTRACT) != 0) {
            if ((access & (Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_NATIVE | Opcodes.ACC_SYNCHRONIZED)) != 0) {
                throw new ModifyFormatException("abstract method cannot be private, static, native or synchronized: " + owner);
            }
        }
    }

    private static int flagOf(Class<? extends Annotation> marker, boolean addMode) {
        String name = marker.getSimpleName();
        if (!addMode) {
            if (!name.startsWith(REMOVE_PREFIX) || name.length() == REMOVE_PREFIX.length()) {
                throw new ModifyFormatException("marker @" + name + " in " + REMOVE_PACKAGE + " must be named " + REMOVE_PREFIX + "<Flag>");
            }
            name = name.substring(REMOVE_PREFIX.length());
        }
        return flagOfConstant(marker, constantName(name));
    }

    private static String constantName(String name) {
        StringBuilder builder = new StringBuilder("ACC_");
        for (int i = 0; i < name.length(); i++) {
            char symbol = name.charAt(i);
            if (Character.isUpperCase(symbol) && i > 0) builder.append('_');
            builder.append(Character.toUpperCase(symbol));
        }
        return builder.toString();
    }

    private static int flagOfConstant(Class<? extends Annotation> marker, String constant) {
        Integer cached = FLAG_CACHE.get(constant);
        if (cached != null) return cached;

        if (BLOCKED_CONSTANTS.contains(constant)) {
            throw new ModifyFormatException("marker @" + marker.getSimpleName() + " cannot change " + constant);
        }

        int flag;
        try {
            flag = Opcodes.class.getField(constant).getInt(null);
        } catch (NoSuchFieldException e) {
            throw new ModifyFormatException("unknown marker @" + marker.getSimpleName() + ": there is no " + constant + " access flag");
        } catch (IllegalAccessException e) {
            throw new ModifyInternalException(e, "cannot read " + constant);
        }

        FLAG_CACHE.put(constant, flag);
        return flag;
    }

    private static void validateTarget(Class<? extends Annotation> marker, MemberKind kind) {
        Target target = marker.getAnnotation(Target.class);
        if (target == null) return;
        for (ElementType elementType : target.value()) if (elementType == kind.elementType()) return;
        throw new ModifyFormatException("marker @" + marker.getSimpleName() + " cannot be applied to a " + kind.displayName());
    }

    private static void validateAllowedFlag(Class<? extends Annotation> marker, MemberKind kind, int flag) {
        if ((kind.allowedFlags() & flag) == 0) {
            throw new ModifyFormatException("marker @" + marker.getSimpleName() + " is not supported on a " + kind.displayName());
        }
    }

    private static ModifyFormatException conflict(AnnotatedElement element, MemberKind kind, String first, String second) {
        return new ModifyFormatException("markers " + first + " and " + second + " cannot be combined on " + kind.displayName() + " " + describe(element));
    }

    private static String describe(AnnotatedElement element) {
        if (element instanceof Member) return ((Member) element).getDeclaringClass().getName() + "." + ((Member) element).getName();
        return String.valueOf(element);
    }
}
