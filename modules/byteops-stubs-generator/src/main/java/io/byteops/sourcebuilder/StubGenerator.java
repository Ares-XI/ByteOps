package io.byteops.sourcebuilder;

import io.byteops.internal.format.ModifyClass;
import io.byteops.internal.util.ModifyConfigFormat;
import io.byteops.sourcebuilder.instrumentation.ByteOpsClassTransformer;
import io.byteops.sourcebuilder.instrumentation.ByteOpsConfigParser;
import io.byteops.sourcebuilder.instrumentation.ByteOpsJarManager;
import io.byteops.sourcebuilder.instrumentation.ClasspathClassParser;
import io.byteops.sourcebuilder.instrumentation.GeneratorClassLoader;
import io.byteops.sourcebuilder.instrumentation.ModifyClassCompiler;
import io.byteops.sourcebuilder.instrumentation.ModifyClassRegistry;
import io.byteops.sourcebuilder.instrumentation.StubsJarWriter;

import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

public final class StubGenerator {
    public static final String PREFIX = "[byteops-stubs] ";

    public static final int EXIT_OK = 0;
    public static final int EXIT_ARGUMENTS = 1;
    public static final int EXIT_MISSING = 2;
    public static final int EXIT_CONFIG = 3;
    public static final int EXIT_COMPILE = 4;
    public static final int EXIT_PARSE = 5;
    public static final int EXIT_IO = 6;

    private static final String CLASS_SUFFIX = ".class";
    private static volatile int warnings;

    private static final String USAGE = String.join(System.lineSeparator(),
            "Usage: StubGeneratorCli <configFile> <classpathDir> <sourceDirs> <modifyClassesDir> <outputDir> [<projectClassesDir>]",
            "  configFile         ByteOps config (json with \"modify\"/\"unlock\")",
            "  classpathDir       directory with dependency jars",
            "  sourceDirs         project source roots, separated by '" + File.pathSeparator + "'",
            "  modifyClassesDir   output directory for compiled @Modify classes",
            "  outputDir          output directory for byteops-stubs.jar",
            "  projectClassesDir  optional directory with compiled project classes");

    public static int run(String[] args) {
        warnings = 0;
        if (args == null || (args.length != 5 && args.length != 6)) {
            err("expected 5 or 6 arguments, got " + (args == null ? 0 : args.length));
            System.err.println(USAGE);
            return EXIT_ARGUMENTS;
        }

        File configFile = new File(args[0]).getAbsoluteFile();
        File classpathDir = new File(args[1]).getAbsoluteFile();
        List<File> sourceDirs = parseSourceDirs(args[2]);
        File modifyClassesDir = new File(args[3]).getAbsoluteFile();
        File outputDir = new File(args[4]).getAbsoluteFile();
        File projectClassesDir = args.length == 6 ? new File(args[5]).getAbsoluteFile() : null;

        if (!configFile.isFile()) {
            err("config file not found: " + configFile);
            return EXIT_MISSING;
        }
        if (!classpathDir.isDirectory()) {
            err("classpath directory not found: " + classpathDir);
            return EXIT_MISSING;
        }
        if (sourceDirs.isEmpty()) {
            err("no existing source directories: " + args[2]);
            return EXIT_MISSING;
        }
        if (projectClassesDir != null && !projectClassesDir.isDirectory()) {
            warn("project classes directory not found, ignoring: " + projectClassesDir);
            projectClassesDir = null;
        }

        info("config            = " + configFile);
        info("classpathDir      = " + classpathDir);
        info("sourceDirs        = " + sourceDirs);
        info("modifyClassesDir  = " + modifyClassesDir);
        info("outputDir         = " + outputDir);
        info("projectClassesDir = " + projectClassesDir);

        try {
            ModifyConfigFormat config = ByteOpsConfigParser.parse(configFile);
            info("modify classes    = " + config.modify);
            info("unlock classes    = " + config.unlock);

            Map<String, byte[]> modifyBytes = ModifyClassCompiler.compile(
                    config.modify,
                    classpathDir.toPath(),
                    sourceDirs,
                    modifyClassesDir.toPath(),
                    projectClassesDir == null ? null : projectClassesDir.toPath());
            for (Map.Entry<String, byte[]> entry : modifyBytes.entrySet()) {
                info("modify bytecode   = " + entry.getKey() + " (" + entry.getValue().length + " bytes)");
            }

            List<Path> jars = ByteOpsJarManager.jars(classpathDir.toPath());
            // The premain transformation code reads the modify class bytecode (ClassBytes.read ->
            // JarClassLoader.getInstance()) and validates through AsmClassParser.getInstance():
            // both slots are filled before the registry is built.
            GeneratorClassLoader.install(modifyBytes, modifyClassesDir.toPath());
            ClasspathClassParser classParser = new ClasspathClassParser(
                    modifyClassesDir.toPath(),
                    projectClassesDir == null ? null : projectClassesDir.toPath(),
                    jars).install();
            ModifyClassRegistry registry = ModifyClassRegistry.build(modifyBytes, config.unlock, classParser);
            for (Map.Entry<String, List<ModifyClass>> entry : registry.bundles().entrySet()) {
                List<String> bundles = new ArrayList<>();
                for (ModifyClass modifyClass : entry.getValue()) {
                    bundles.add(modifyClass.getModifyClassName().replace('/', '.'));
                }
                info("target            = " + entry.getKey().replace('/', '.') + " <- " + bundles);
            }
            if (!registry.unlocked().isEmpty()) {
                info("unlock internal   = " + registry.unlocked());
            }
            info("registry          = " + registry.bundles().size() + " target(s), "
                    + registry.bundleCount() + " bundle(s), " + registry.unlocked().size() + " unlock(s)");

            info("jars              = " + jars.size());
            Stats stats = new Stats();
            try (StubsJarWriter writer = new StubsJarWriter(outputDir.toPath())) {
                ByteOpsJarManager.forEachEntry(jars, (name, bytes) -> {
                    writer.add(name, transformEntry(name, bytes, registry, stats));
                    stats.entries++;
                });

                for (String target : registry.bundles().keySet()) {
                    if (!stats.targets.contains(target)) {
                        warn("target class not found in classpath: " + target.replace('/', '.'));
                    }
                }
                for (String unlock : registry.unlocked()) {
                    if (!stats.unlockedClasses.contains(unlock)) {
                        warn("unlock class not found in classpath: " + unlock.replace('/', '.'));
                    }
                }

                info("stubs jar         = " + writer.jarFile());
                info("stubs entries     = " + stats.entries + " (" + stats.classes + " classes, "
                        + stats.resources + " resources)");
                info("transformed       = " + stats.transformed + " class(es) from "
                        + stats.targets.size() + " target(s)");
                info("unlocked          = " + stats.unlocked + " class(es)");
                info("warnings          = " + warnings);
            }
            return EXIT_OK;
        } catch (StubGenerationException e) {
            err(e.getMessage());
            return e.exitCode();
        }
    }

    /**
     * Transforms one entry of the stubs jar: the {@code @Modify} bundles of a target class first,
     * then the {@code unlock} of the class; resources are copied as is.
     */
    private static byte[] transformEntry(String name, byte[] bytes, ModifyClassRegistry registry, Stats stats) {
        if (!name.endsWith(CLASS_SUFFIX)) {
            stats.resources++;
            return bytes;
        }
        stats.classes++;
        String internalName = name.substring(0, name.length() - CLASS_SUFFIX.length());
        byte[] result = bytes;

        List<ModifyClass> bundles = registry.bundlesFor(internalName);
        if (!bundles.isEmpty()) {
            stats.targets.add(internalName);
            result = ByteOpsClassTransformer.applyBundles(result, bundles);
            stats.transformed++;
        }
        if (registry.isUnlocked(internalName)) {
            try {
                result = ByteOpsClassTransformer.unlock(result);
                stats.unlockedClasses.add(internalName);
                stats.unlocked++;
            } catch (Throwable t) {
                warn("failed to unlock " + internalName.replace('/', '.') + ", class left unchanged: " + t);
            }
        }
        return result;
    }

    /** Counters of the transformation run. */
    private static final class Stats {
        int entries;
        int classes;
        int resources;
        int transformed;
        int unlocked;
        final Set<String> targets = new LinkedHashSet<>();
        final Set<String> unlockedClasses = new LinkedHashSet<>();
    }

    private static List<File> parseSourceDirs(String raw) {
        List<File> dirs = new ArrayList<>();
        for (String entry : raw.split(Pattern.quote(File.pathSeparator))) {
            if (entry.isEmpty()) continue;
            File dir = new File(entry).getAbsoluteFile();
            if (dir.isDirectory()) {
                dirs.add(dir);
            } else {
                warn("source directory not found, ignoring: " + dir);
            }
        }
        return dirs;
    }

    public static void info(String message) {
        System.out.println(PREFIX + message);
    }

    public static void warn(String message) {
        warnings++;
        System.err.println(PREFIX + "WARN " + message);
    }

    public static void err(String message) {
        System.err.println(PREFIX + "ERROR " + message);
    }

    /** Number of warnings printed by the last {@link #run(String[])} call. */
    public static int warnings() {
        return warnings;
    }

    private StubGenerator() {}
}
