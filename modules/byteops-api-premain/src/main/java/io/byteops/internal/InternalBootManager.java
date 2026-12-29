package io.byteops.internal;

import io.byteops.premainapi.boot.PremainManager;
import io.byteops.shadow.ShadowUtils;
import org.jetbrains.annotations.ApiStatus;

import java.io.File;
import java.io.PrintStream;
import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

@ApiStatus.Internal
public final class InternalBootManager extends ShadowUtils {
    private static final InternalBootManager instance = new InternalBootManager();
    private static volatile boolean isLocked = false;

    private volatile String jsonName = "byte-ops";
    private volatile boolean logParser = true;
    private volatile File[] classPath = new File[0];
    private volatile Class<?>[] blockedClasses = new Class<?>[0];
    private volatile PrintStream stream = System.out;
    private volatile Instrumentation instrumentation;

    public static InternalBootManager getInstance() {
        return instance;
    }

    private static String getCurrentJarPath(PrintStream stream) {
        try {
            URL location = PremainManager.class.getProtectionDomain().getCodeSource().getLocation();
            File file = new File(location.toURI());
            return file.isFile() ? file.getAbsolutePath() : null;
        } catch (Exception e) {
            e.printStackTrace(stream);
            return null;
        }
    }

    public synchronized void init(Instrumentation inst, File[] jarLibraries, File[] jarsToModify, String name, String version, String jsonConfigName, boolean isLogParser, Class<?>[] classesToBlock, PrintStream printStream) {
        if (isLocked) return;

        if (printStream == null) printStream = System.out;
        if (inst == null) {
            new NullPointerException("Instrumentation must be not null").printStackTrace(printStream);
            return;
        }

        if (jsonConfigName == null) jsonConfigName = "byte-ops";
        if (classesToBlock == null) classesToBlock = new Class<?>[0];

        List<File> jarLibs = new ArrayList<>();
        List<File> jarClasspath = new ArrayList<>();

        String jarPath = getCurrentJarPath(printStream);
        if (jarPath != null) jarLibs.add(new File(jarPath));

        if (jarLibraries != null) for (File file : jarLibraries) if (file != null && file.getName().endsWith(".jar")) jarLibs.add(file);
        if (jarsToModify != null) for (File file : jarsToModify) if (file != null && file.getName().endsWith(".jar")) jarClasspath.add(file);

        if (jarLibs.isEmpty()) printStream.println("[WARN]: Libraries are empty");
        if (jarClasspath.isEmpty()) printStream.println("[WARN]: ClassPath are empty");

        printStream.println("=====================================");
        printStream.println("|| " + name + " started! Version: " + version);
        printStream.println("=====================================");

        classPath = jarClasspath.toArray(new File[0]);
        jsonName = jsonConfigName;
        logParser = isLogParser;
        blockedClasses = classesToBlock;
        stream = printStream;

        try {
            super.initAll(jarLibs.toArray(new File[0]));
            ClassFileTransformer transformer = super.getTransformer();
            if (transformer == null) throw new IllegalStateException("transformer was not created");
            inst.addTransformer(transformer);
            instrumentation = inst;
            isLocked = true;
        } catch (Throwable t) {
            t.printStackTrace(stream);
            try {
                super.shutdownAll();
            } catch (Throwable cleanupError) {
                cleanupError.printStackTrace(stream);
            }
            instrumentation = null;
            isLocked = false;
        }
    }

    public synchronized void shutdown() {
        if (!isLocked) return;

        Instrumentation current = instrumentation;
        ClassFileTransformer transformer = super.getTransformer();
        if (current != null && transformer != null) {
            try {
                current.removeTransformer(transformer);
            } catch (Throwable t) {
                t.printStackTrace(stream);
            }
        }

        try {
            super.shutdownAll();
        } catch (Throwable t) {
            t.printStackTrace(stream);
        }

        instrumentation = null;
        isLocked = false;
    }

    public String getJsonName() {
        return jsonName;
    }

    public boolean isLogParser() {
        return logParser;
    }

    public File[] getClassPath() {
        return classPath;
    }

    public Class<?>[] getBlockedClasses() {
        return blockedClasses;
    }

    public PrintStream getPrintStream() {
        return stream;
    }

    private InternalBootManager() {}
}