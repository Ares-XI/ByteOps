package io.byteops.premainapi.boot;

import java.io.PrintStream;
import java.util.function.Consumer;

public final class PremainConfig {
    public boolean logParser = true;
    public String name = "ByteOps";
    public String version = "1.0-alpha-build-0";
    public String configName = "byte-ops";
    public Class<?>[] blockedClasses = {};
    public PrintStream printStream = System.out;

    public static PremainConfig builder(Consumer<PremainConfig> consumer) {
        PremainConfig config = new PremainConfig();
        consumer.accept(config);
        return config;
    }

    private PremainConfig() {}
}
