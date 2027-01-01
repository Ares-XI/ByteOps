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

public final class StubsJarWriter implements Closeable {
    public static final String MODULE_GROUP = "io.byteops";
    public static final String MODULE_NAME = "byteops-stubs";
    public static final String MODULE_VERSION = "1.0.0";
    public static final String MODULE_NOTATION = MODULE_GROUP + ":" + MODULE_NAME + ":" + MODULE_VERSION;
    public static final String FILE_PREFIX = MODULE_NAME;
    public static final String FILE_NAME = MODULE_NAME + "-" + MODULE_VERSION + ".jar";

    private static final String MANIFEST_NAME = "META-INF/MANIFEST.MF";
    private static final byte[] MANIFEST = "Manifest-Version: 1.0\r\n\r\n".getBytes(StandardCharsets.UTF_8);
    private static final long FIXED_TIME = 0L;

    private final Path jarFile;
    private final JarOutputStream out;
    private int entryCount;

    public StubsJarWriter(Path outputDir) {
        clean(outputDir);
        this.jarFile = outputDir.resolve(FILE_NAME);
        try {
            OutputStream stream = new BufferedOutputStream(Files.newOutputStream(jarFile));
            this.out = new JarOutputStream(stream);
            writeEntry(MANIFEST_NAME, MANIFEST);
        } catch (IOException e) {
            throw new StubGenerationException(StubGenerator.EXIT_IO, "failed to create " + jarFile + ": " + e.getMessage(), e);
        }
    }

    public void add(String name, byte[] bytes) {
        try {
            writeEntry(name, bytes);
        } catch (IOException e) {
            throw new StubGenerationException(StubGenerator.EXIT_IO, "failed to write " + name + " to " + jarFile + ": " + e.getMessage(), e);
        }
        entryCount++;
    }

    public Path jarFile() {
        return jarFile;
    }
    public int entryCount() {
        return entryCount;
    }

    @Override
    public void close() {
        try {
            out.close();
        } catch (IOException e) {
            throw new StubGenerationException(StubGenerator.EXIT_IO, "failed to finish " + jarFile + ": " + e.getMessage(), e);
        }
    }

    private void writeEntry(String name, byte[] bytes) throws IOException {
        JarEntry entry = new JarEntry(name);
        entry.setTime(FIXED_TIME);
        out.putNextEntry(entry);
        out.write(bytes);
        out.closeEntry();
    }

    private static void clean(Path outputDir) {
        try {
            if (Files.isDirectory(outputDir)) try (Stream<Path> paths = Files.walk(outputDir)) {
                paths.sorted(Comparator.reverseOrder()).filter(path -> !path.equals(outputDir)).forEach(StubsJarWriter::delete);
            }
            Files.createDirectories(outputDir);
        } catch (IOException | UncheckedIOException e) {
            throw new StubGenerationException(StubGenerator.EXIT_IO, "failed to clean " + outputDir + ": " + e.getMessage(), e);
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
