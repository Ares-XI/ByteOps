package io.byteops.sourcebuilder.instrumentation;

import io.byteops.sourcebuilder.StubGenerationException;
import io.byteops.sourcebuilder.StubGenerator;

import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Compiles the {@code @Modify} classes listed in the ByteOps config into {@code modifyClassesDir}
 * and returns their bytecode.
 *
 * <p>Each entry of {@code modifyClasses} is a fully qualified class name:
 * <ol>
 *     <li>if {@code <srcDir>/a/b/C.java} exists in one of the {@code sourceDirs}, the source is
 *     compiled with {@code javax.tools.JavaCompiler} (classpath = jars of {@code classpathDir} +
 *     {@code projectClassesDir}, sourcepath = {@code sourceDirs});</li>
 *     <li>otherwise a precompiled {@code a/b/C.class} is taken as is from the jars of
 *     {@code classpathDir} (e.g. the {@code @Modify} class lives in another artifact).</li>
 * </ol>
 */
public final class ModifyClassCompiler {
    /**
     * Compiles/resolves the {@code @Modify} classes.
     *
     * @param modifyClasses    fully qualified names of the {@code @Modify} classes, config order
     * @param classpathDir     directory with the dependency jars
     * @param sourceDirs       source roots of the project (may be empty)
     * @param modifyClassesDir output directory for the compiled classes; cleaned before compiling
     * @param projectClassesDir optional directory with the compiled project classes (may be {@code null})
     * @return {@code fqn -> classfile bytes}, config order
     * @throws StubGenerationException with {@link StubGenerator#EXIT_COMPILE} when a class cannot be
     *                                 compiled or resolved, or {@link StubGenerator#EXIT_IO} when
     *                                 {@code modifyClassesDir} cannot be prepared
     */
    public static Map<String, byte[]> compile(List<String> modifyClasses, Path classpathDir, List<File> sourceDirs,
                                              Path modifyClassesDir, Path projectClassesDir) {
        Map<String, byte[]> result = new LinkedHashMap<>();
        if (modifyClasses == null || modifyClasses.isEmpty()) {
            return result;
        }

        List<Path> jars = ByteOpsJarManager.jars(classpathDir);
        cleanDirectory(modifyClassesDir);

        List<File> sources = new ArrayList<>();
        for (String fqn : modifyClasses) {
            File source = findSource(fqn, sourceDirs);
            if (source != null) {
                sources.add(source);
            }
        }
        if (!sources.isEmpty()) {
            compileSources(sources, classpath(jars, projectClassesDir), sourceDirs, modifyClassesDir);
        }

        for (String fqn : modifyClasses) {
            byte[] bytes = readClass(modifyClassesDir, fqn);
            if (bytes == null) {
                bytes = readClassFromJars(jars, fqn);
            }
            if (bytes == null) {
                throw new StubGenerationException(StubGenerator.EXIT_COMPILE,
                        "cannot resolve @Modify class " + fqn + ": no source in " + sourceDirs
                                + " and no compiled class in " + modifyClassesDir + " or in the jars of " + classpathDir);
            }
            result.put(fqn, bytes);
        }
        return result;
    }

    private static void compileSources(List<File> sources, String classpath, List<File> sourceDirs, Path modifyClassesDir) {
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) {
            throw new StubGenerationException(StubGenerator.EXIT_COMPILE,
                    "no system Java compiler available: run the generator with a JDK (not a JRE)");
        }

        DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
        boolean success;
        try (StandardJavaFileManager fileManager = compiler.getStandardFileManager(diagnostics, null, StandardCharsets.UTF_8)) {
            List<String> options = new ArrayList<>();
            options.add("-classpath");
            options.add(classpath);
            options.add("-sourcepath");
            options.add(join(sourceDirs));
            options.add("-d");
            options.add(modifyClassesDir.toString());
            options.add("-proc:none");
            options.add("-nowarn");
            options.add("-encoding");
            options.add("UTF-8");

            Iterable<? extends JavaFileObject> units = fileManager.getJavaFileObjectsFromFiles(sources);
            success = Boolean.TRUE.equals(compiler.getTask(null, fileManager, diagnostics, options, null, units).call());
        } catch (IOException e) {
            throw new StubGenerationException(StubGenerator.EXIT_COMPILE,
                    "failed to compile @Modify classes: " + e.getMessage(), e);
        }

        for (Diagnostic<? extends JavaFileObject> diagnostic : diagnostics.getDiagnostics()) {
            StubGenerator.err(format(diagnostic));
        }
        if (!success) {
            throw new StubGenerationException(StubGenerator.EXIT_COMPILE,
                    "compilation of @Modify classes failed: " + sources.size() + " source(s)");
        }
    }

    private static File findSource(String fqn, List<File> sourceDirs) {
        String relative = fqn.replace('.', File.separatorChar) + ".java";
        if (sourceDirs == null) {
            return null;
        }
        for (File dir : sourceDirs) {
            File candidate = new File(dir, relative);
            if (candidate.isFile()) {
                return candidate;
            }
        }
        return null;
    }

    private static byte[] readClass(Path directory, String fqn) {
        Path file = directory.resolve(fqn.replace('.', '/') + ".class");
        if (!Files.isRegularFile(file)) {
            return null;
        }
        try {
            return Files.readAllBytes(file);
        } catch (IOException e) {
            throw new StubGenerationException(StubGenerator.EXIT_IO, "failed to read " + file + ": " + e.getMessage(), e);
        }
    }

    private static byte[] readClassFromJars(List<Path> jars, String fqn) {
        ByteOpsJarManager.JarClass found = ByteOpsJarManager.findClass(jars, fqn.replace('.', '/'));
        if (found == null) {
            return null;
        }
        StubGenerator.info("using precompiled @Modify class " + fqn + " from " + found.jar().getFileName());
        return found.bytes();
    }

    private static String classpath(List<Path> jars, Path projectClassesDir) {
        List<String> entries = new ArrayList<>();
        for (Path jar : jars) {
            entries.add(jar.toString());
        }
        if (projectClassesDir != null && Files.isDirectory(projectClassesDir)) {
            entries.add(projectClassesDir.toString());
        }
        return String.join(File.pathSeparator, entries);
    }

    private static String join(List<File> dirs) {
        List<String> entries = new ArrayList<>();
        for (File dir : dirs) {
            entries.add(dir.getAbsolutePath());
        }
        return String.join(File.pathSeparator, entries);
    }

    private static void cleanDirectory(Path directory) {
        try {
            Files.createDirectories(directory);
            try (Stream<Path> entries = Files.list(directory)) {
                for (Path entry : (Iterable<Path>) entries::iterator) {
                    deleteRecursively(entry);
                }
            }
        } catch (IOException e) {
            throw new StubGenerationException(StubGenerator.EXIT_IO,
                    "failed to prepare " + directory + ": " + e.getMessage(), e);
        }
    }

    private static void deleteRecursively(Path path) throws IOException {
        if (Files.isDirectory(path)) {
            try (Stream<Path> children = Files.list(path)) {
                for (Path child : (Iterable<Path>) children::iterator) {
                    deleteRecursively(child);
                }
            }
        }
        Files.delete(path);
    }

    private static String format(Diagnostic<? extends JavaFileObject> diagnostic) {
        StringBuilder message = new StringBuilder();
        JavaFileObject source = diagnostic.getSource();
        if (source != null) {
            message.append(source.getName());
            if (diagnostic.getLineNumber() > 0) {
                message.append(':').append(diagnostic.getLineNumber());
            }
            message.append(": ");
        }
        message.append(diagnostic.getKind().name().toLowerCase(Locale.ROOT)).append(": ");
        message.append(diagnostic.getMessage(null));
        return message.toString();
    }

    private ModifyClassCompiler() {}
}
