package io.byteops.sourcebuilder;

import org.gradle.api.provider.Property;

public abstract class ByteOpsExtension {
    public abstract Property<String> getConfigName();
}
