package io.byteops.sourcebuilder.instrumentation;

public final class UnlockedClasses {
    public static String normalize(String name) {
        if (name == null) return null;
        String trimmed = name.trim();

        if (trimmed.isEmpty() || trimmed.indexOf('/') >= 0) return trimmed;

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
            if (internal.length() > 0) internal.append('/');
            internal.append(parts[i]);
        }

        if (internal.length() > 0) internal.append('/');

        for (int i = classStart; i < parts.length; i++) {
            if (i > classStart) internal.append('$');
            internal.append(parts[i]);
        }

        return internal.toString();
    }

    private UnlockedClasses() {}
}
