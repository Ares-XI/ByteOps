package io.byteops.sourcebuilder.instrumentation;

import io.byteops.sourcebuilder.StubGenerationException;
import io.byteops.sourcebuilder.StubGenerator;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Works with the dependency jars collected in {@code classpathDir}.
 */
public final class ByteOpsJarManager {
    /**
     * Service entries of the jars that are left out of the merged stubs jar: the manifest, the
     * signature files of the original jars, {@code module-info.class} and the multi-release
     * {@code META-INF/versions/**} tree.
     */
    private static final Pattern SIGNATURE = Pattern.compile("META-INF/[^/]+\\.(SF|DSA|RSA)", Pattern.CASE_INSENSITIVE);
    private static final String VERSIONS_PREFIX = "META-INF/versions/";

    /** Visitor of {@link #forEachEntry}: one call per unique entry of the jars. */
    @FunctionalInterface
    public interface EntryVisitor {
        /**
         * @param name  name of the jar entry
         * @param bytes content of the jar entry
         */
        void visit(String name, byte[] bytes);
    }

    /**
     * All {@code *.jar} files of the directory, sorted by file name (stable order of the merged
     * stubs jar: the first jar that defines an entry wins).
     *
     * @throws StubGenerationException with {@link StubGenerator#EXIT_MISSING} when the directory
     *                                 does not exist, or {@link StubGenerator#EXIT_IO} when it
     *                                 cannot be listed
     */
    public static List<Path> jars(Path classpathDir) {
        if (classpathDir == null || !Files.isDirectory(classpathDir)) {
            throw new StubGenerationException(StubGenerator.EXIT_MISSING, "classpath directory not found: " + classpathDir);
        }

        List<Path> jars = new ArrayList<>();
        try (Stream<Path> files = Files.list(classpathDir)) {
            files.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(".jar"))
                    .forEach(jars::add);
        } catch (IOException e) {
            throw new StubGenerationException(StubGenerator.EXIT_IO,
                    "failed to list " + classpathDir + ": " + e.getMessage(), e);
        }

        jars.sort(Comparator.comparing(path -> path.getFileName().toString()));
        return jars;
    }

    /** Class found in a jar: the jar that contains it and the classfile bytes. */
    public record JarClass(Path jar, byte[] bytes) {}

    /**
     * Looks for {@code <internalName>.class} in the jars (in order).
     *
     * @return the first match, or {@code null} when no jar contains the class
     * @throws StubGenerationException with {@link StubGenerator#EXIT_IO} when a jar cannot be read
     */
    public static JarClass findClass(List<Path> jars, String internalName) {
        String entryName = internalName + ".class";
        for (Path jar : jars) {
            try (JarFile file = new JarFile(jar.toFile())) {
                JarEntry entry = file.getJarEntry(entryName);
                if (entry == null) {
                    continue;
                }
                try (InputStream in = file.getInputStream(entry)) {
                    return new JarClass(jar, in.readAllBytes());
                }
            } catch (IOException e) {
                throw new StubGenerationException(StubGenerator.EXIT_IO,
                        "failed to read " + jar + ": " + e.getMessage(), e);
            }
        }
        return null;
    }

    /**
     * Service entries are skipped when the stubs jar is merged: {@code META-INF/MANIFEST.MF},
     * {@code META-INF/*.SF|*.DSA|*.RSA}, {@code module-info.class} and {@code META-INF/versions/**}.
     *
     * @param name name of the jar entry
     * @return {@code true} when the entry must not be copied to the stubs jar
     */
    public static boolean isServiceEntry(String name) {
        if (name == null || name.isEmpty()) {
            return true;
        }
        if ("META-INF/MANIFEST.MF".equalsIgnoreCase(name)) {
            return true;
        }
        if (name.equals("module-info.class") || name.endsWith("/module-info.class")) {
            return true;
        }
        if (name.startsWith(VERSIONS_PREFIX)) {
            return true;
        }
        return SIGNATURE.matcher(name).matches();
    }

    /**
     * Visits every unique non-service entry of the jars in order: the first jar that defines an
     * entry wins, duplicates and {@link #isServiceEntry(String) service entries} are skipped,
     * directories are not reported.
     *
     * @throws StubGenerationException with {@link StubGenerator#EXIT_IO} when a jar cannot be read
     */
    public static void forEachEntry(List<Path> jars, EntryVisitor visitor) {
        Set<String> seen = new HashSet<>();
        for (Path jar : jars) {
            try (JarFile file = new JarFile(jar.toFile())) {
                Enumeration<JarEntry> entries = file.entries();
                while (entries.hasMoreElements()) {
                    JarEntry entry = entries.nextElement();
                    if (entry.isDirectory()) {
                        continue;
                    }
                    String name = entry.getName();
                    if (isServiceEntry(name) || !seen.add(name)) {
                        continue;
                    }
                    try (InputStream in = file.getInputStream(entry)) {
                        visitor.visit(name, in.readAllBytes());
                    }
                }
            } catch (IOException e) {
                throw new StubGenerationException(StubGenerator.EXIT_IO,
                        "failed to read " + jar + ": " + e.getMessage(), e);
            }
        }
    }

    private ByteOpsJarManager() {}
}
