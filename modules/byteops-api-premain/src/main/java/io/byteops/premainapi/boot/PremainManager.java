package io.byteops.premainapi.boot;

import io.byteops.internal.InternalBootManager;

import java.io.File;
import java.lang.instrument.Instrumentation;

public final class PremainManager {
    private PremainManager() {}

    public static void initPremainApi(Instrumentation inst, File[] libs, File[] classpath, PremainConfig config) {
        InternalBootManager.getInstance().init(inst, libs, classpath, config.name, config.version, config.configName, config.logParser, config.blockedClasses, config.printStream);
    }

    public static void shutdown() {
        InternalBootManager.getInstance().shutdown();
    }
}