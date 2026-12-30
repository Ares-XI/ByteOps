package io.byteops.sourcebuilder;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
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
    public static final int EXIT_NOT_IMPLEMENTED = 7;

    private static final String USAGE = String.join(System.lineSeparator(),
            "Usage: StubGeneratorCli <configFile> <classpathDir> <sourceDirs> <modifyClassesDir> <outputDir> [<projectClassesDir>]",
            "  configFile         ByteOps config (json with \"modify\"/\"unlock\")",
            "  classpathDir       directory with dependency jars",
            "  sourceDirs         project source roots, separated by '" + File.pathSeparator + "'",
            "  modifyClassesDir   output directory for compiled @Modify classes",
            "  outputDir          output directory for byteops-stubs.jar",
            "  projectClassesDir  optional directory with compiled project classes");

    public static int run(String[] args) {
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

        err("stub pipeline is not implemented yet (stages 2-4 of the plan)");
        return EXIT_NOT_IMPLEMENTED;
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
        System.err.println(PREFIX + "WARN " + message);
    }

    public static void err(String message) {
        System.err.println(PREFIX + "ERROR " + message);
    }

    private StubGenerator() {}
}
