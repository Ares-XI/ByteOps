package io.byteops.sourcebuilder.instrumentation;

import io.byteops.sourcebuilder.StubGenerationException;
import io.byteops.sourcebuilder.StubGenerator;

import java.io.BufferedOutputStream;
import java.io.Closeable;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.stream.Stream;

/**
 * Writes the merged stubs jar {@code <outputDir>/byteops-stubs.jar}: a minimal manifest and all
 * entries with a fixed timestamp, so the same inputs produce the same jar.
 */
public final class StubsJarWriter implements Closeable {
    public static final String FILE_NAME = "byteops-stubs.jar";

    private static final String MANIFEST_NAME = "META-INF/MANIFEST.MF";
    private static final byte[] MANIFEST = "Manifest-Version: 1.0\r\n\r\n".getBytes(StandardCharsets.UTF_8);
    private static final long FIXED_TIME = 0L;

    private final Path jarFile;
    private final JarOutputStream out;
    private int entryCount;

    /**
     * Cleans {@code outputDir} and creates {@code <outputDir>/byteops-stubs.jar}.
     *
     * @throws StubGenerationException with {@link StubGenerator#EXIT_IO} when the directory or the
     *                                 jar cannot be created
     */
    public StubsJarWriter(Path outputDir) {
        clean(outputDir);
        this.jarFile = outputDir.resolve(FILE_NAME);
        try {
            OutputStream stream = new BufferedOutputStream(Files.newOutputStream(jarFile));
            this.out = new JarOutputStream(stream);
            writeEntry(MANIFEST_NAME, MANIFEST);
        } catch (IOException e) {
            throw new StubGenerationException(StubGenerator.EXIT_IO,
                    "failed to create " + jarFile + ": " + e.getMessage(), e);
        }
    }

    /**
     * Adds an entry; the entry name must be unique in the jar.
     *
     * @throws StubGenerationException with {@link StubGenerator#EXIT_IO} when the entry cannot be written
     */
    public void add(String name, byte[] bytes) {
        try {
            writeEntry(name, bytes);
        } catch (IOException e) {
            throw new StubGenerationException(StubGenerator.EXIT_IO,
                    "failed to write " + name + " to " + jarFile + ": " + e.getMessage(), e);
        }
        entryCount++;
    }

    public Path jarFile() {
        return jarFile;
    }

    /** Number of entries added with {@link #add(String, byte[])}, the manifest is not counted. */
    public int entryCount() {
        return entryCount;
    }

    @Override
    public void close() {
        try {
            out.close();
        } catch (IOException e) {
            throw new StubGenerationException(StubGenerator.EXIT_IO,
                    "failed to finish " + jarFile + ": " + e.getMessage(), e);
        }
    }

    private void writeEntry(String name, byte[] bytes) throws IOException {
        JarEntry entry = new JarEntry(name);
        entry.setTime(FIXED_TIME);
        out.putNextEntry(entry);
        out.write(bytes);
        out.closeEntry();
    }

    /** Deletes the content of the output directory and creates the directory itself. */
    private static void clean(Path outputDir) {
        try {
            if (Files.isDirectory(outputDir)) {
                try (Stream<Path> paths = Files.walk(outputDir)) {
                    paths.sorted(Comparator.reverseOrder())
                            .filter(path -> !path.equals(outputDir))
                            .forEach(StubsJarWriter::delete);
                }
            }
            Files.createDirectories(outputDir);
        } catch (IOException | UncheckedIOException e) {
            throw new StubGenerationException(StubGenerator.EXIT_IO,
                    "failed to clean " + outputDir + ": " + e.getMessage(), e);
        }
    }

    private static void delete(Path path) {
        try {
            Files.delete(path);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
