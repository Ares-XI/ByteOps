package io.byteops.internal.asm;

import org.jetbrains.annotations.ApiStatus;
import org.objectweb.asm.Type;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Annotation read from bytecode. Values keep the ASM representation: primitives and {@link String} as is,
 * class literals as {@link Type}, enums as {@link EnumConstant}, nested annotations as {@link AnnotationData}
 * and arrays as {@link List}.
 *
 * <p>Values equal to the annotation default are not stored in the class file, so callers read them through the
 * {@code *Or} accessors with an explicit default.
 */
@ApiStatus.Internal
public final class AnnotationData {
    private final String descriptor;
    private final Map<String, Object> values;

    public AnnotationData(String descriptor, Map<String, Object> values) {
        this.descriptor = descriptor;
        this.values = values == null || values.isEmpty()
                ? Collections.<String, Object>emptyMap()
                : Collections.unmodifiableMap(new LinkedHashMap<>(values));
    }

    public String descriptor() {
        return descriptor;
    }

    public boolean has(String name) {
        return values.containsKey(name);
    }

    public Object value(String name) {
        return values.get(name);
    }

    public String string(String name, String fallback) {
        Object value = values.get(name);
        return value instanceof String ? (String) value : fallback;
    }

    public int integer(String name, int fallback) {
        Object value = values.get(name);
        return value instanceof Number ? ((Number) value).intValue() : fallback;
    }

    public boolean bool(String name, boolean fallback) {
        Object value = values.get(name);
        return value instanceof Boolean ? (Boolean) value : fallback;
    }

    public Type type(String name) {
        Object value = values.get(name);
        return value instanceof Type ? (Type) value : null;
    }

    public AnnotationData nested(String name) {
        Object value = values.get(name);
        return value instanceof AnnotationData ? (AnnotationData) value : null;
    }

    public List<Object> array(String name) {
        Object value = values.get(name);
        return value instanceof List ? castList(value) : Collections.<Object>emptyList();
    }

    public String enumName(String name, String fallback) {
        Object value = values.get(name);
        return value instanceof EnumConstant ? ((EnumConstant) value).name() : fallback;
    }

    @SuppressWarnings("unchecked")
    private static List<Object> castList(Object value) {
        return Collections.unmodifiableList((List<Object>) value);
    }

    @Override
    public String toString() {
        return descriptor + values;
    }

    /** Enum constant value: declared enum descriptor plus the constant name. */
    public static final class EnumConstant {
        private final String descriptor;
        private final String name;

        public EnumConstant(String descriptor, String name) {
            this.descriptor = descriptor;
            this.name = name;
        }

        public String descriptor() {
            return descriptor;
        }

        public String name() {
            return name;
        }

        @Override
        public String toString() {
            return name;
        }
    }
}
