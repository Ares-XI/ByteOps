package io.byteops.sourcebuilder.instrumentation;

/**
 * Normalizes the {@code unlock} class names from the ByteOps config into internal names.
 *
 * <p>Accepted forms: binary name ({@code a.b.C}), nested class written with dots
 * ({@code a.b.Outer.Inner}) and an internal name ({@code a/b/C}). The first segment that starts
 * with an upper case letter begins the class name; the following segments are nested classes
 * ({@code Outer.Inner} → {@code Outer$Inner}). When no segment starts with an upper case letter,
 * only the last segment is treated as the class name.
 */
public final class UnlockedClasses {
    /**
     * @param name class name from the config
     * @return internal name ({@code a/b/C}, {@code a/b/Outer$Inner}); {@code null} for {@code null}
     */
    public static String normalize(String name) {
        if (name == null) {
            return null;
        }
        String trimmed = name.trim();
        if (trimmed.isEmpty() || trimmed.indexOf('/') >= 0) {
            return trimmed;
        }

        String[] parts = trimmed.split("\\.");
        int classStart = parts.length - 1;
        for (int i = 0; i < parts.length; i++) {
            if (!parts[i].isEmpty() && Character.isUpperCase(parts[i].charAt(0))) {
                classStart = i;
                break;
            }
        }

        StringBuilder internal = new StringBuilder();
        for (int i = 0; i < classStart; i++) {
            if (internal.length() > 0) {
                internal.append('/');
            }
            internal.append(parts[i]);
        }
        if (internal.length() > 0) {
            internal.append('/');
        }
        for (int i = classStart; i < parts.length; i++) {
            if (i > classStart) {
                internal.append('$');
            }
            internal.append(parts[i]);
        }
        return internal.toString();
    }

    private UnlockedClasses() {}
}
