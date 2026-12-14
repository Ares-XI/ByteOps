package io.byteops.internal.format.data;

import org.jetbrains.annotations.ApiStatus;

import java.util.Objects;

/**
 * Maps a member reference from a modify class to the corresponding member in the target class.
 */
@ApiStatus.Internal
public final class MemberMapping {
    private final String owner;
    private final String name;

    public MemberMapping(String owner, String name) {
        this.owner = owner;
        this.name = name;
    }

    public String owner() {
        return owner;
    }

    public String name() {
        return name;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof MemberMapping)) return false;
        MemberMapping mapping = (MemberMapping) other;
        return Objects.equals(owner, mapping.owner) && Objects.equals(name, mapping.name);
    }

    @Override
    public int hashCode() {
        return Objects.hash(owner, name);
    }
}
