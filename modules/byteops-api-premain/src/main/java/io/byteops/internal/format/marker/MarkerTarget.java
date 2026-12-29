package io.byteops.internal.format.marker;

import io.byteops.internal.exceptions.ModifyFormatException;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
public final class MarkerTarget {
    public enum Kind {
        CLASS("class"),
        FIELD("field"),
        METHOD("method");

        private final String displayName;

        Kind(String displayName) {
            this.displayName = displayName;
        }

        public String displayName() {
            return displayName;
        }
    }

    private final Kind kind;
    private final String name;
    private final String desc;
    private final MarkerFlags flags;

    private MarkerTarget(Kind kind, String name, String desc, MarkerFlags flags) {
        this.kind = kind;
        this.name = name;
        this.desc = desc;
        this.flags = flags;
    }

    public static MarkerTarget ofClass(MarkerFlags flags) {
        return new MarkerTarget(Kind.CLASS, null, null, requireFlags(flags));
    }

    public static MarkerTarget ofField(String name, String desc, MarkerFlags flags) {
        return new MarkerTarget(Kind.FIELD, requireName(name), desc, requireFlags(flags));
    }

    public static MarkerTarget ofMethod(String name, String desc, MarkerFlags flags) {
        return new MarkerTarget(Kind.METHOD, requireName(name), requireDesc(desc), requireFlags(flags));
    }

    public Kind kind() {
        return kind;
    }

    public String name() {
        return name;
    }

    public String desc() {
        return desc;
    }

    public MarkerFlags flags() {
        return flags;
    }

    public String describe() {
        if (kind == Kind.CLASS) return "class";
        return kind.displayName() + " " + name + (desc == null ? "" : desc);
    }

    private static MarkerFlags requireFlags(MarkerFlags flags) {
        if (flags == null || flags.isEmpty()) throw new ModifyFormatException("marker target requires at least one access flag");
        return flags;
    }

    private static String requireName(String name) {
        if (name == null || name.isEmpty()) throw new ModifyFormatException("marker target requires a member name");
        return name;
    }

    private static String requireDesc(String desc) {
        if (desc == null || desc.isEmpty()) throw new ModifyFormatException("marker target method requires a descriptor");
        return desc;
    }
}
