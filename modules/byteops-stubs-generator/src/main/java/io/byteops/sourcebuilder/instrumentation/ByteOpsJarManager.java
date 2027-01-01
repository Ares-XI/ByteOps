package io.byteops.sourcebuilder.instrumentation;

import io.byteops.sourcebuilder.StubGenerationException;
import io.byteops.sourcebuilder.StubGenerator;

import java.io.ByteArrayOutputStream;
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

public final class ByteOpsJarManager {
    private static final Pattern SIGNATURE = Pattern.compile("META-INF/[^/]+\\.(SF|DSA|RSA)", Pattern.CASE_INSENSITIVE);
    private static final String VERSIONS_PREFIX = "META-INF/versions/";

    @FunctionalInterface
    public interface EntryVisitor {
        void visit(String name, byte[] bytes);
    }

    public static List<Path> jars(Path classpathDir) {
        if (classpathDir == null || !Files.isDirectory(classpathDir)) throw new StubGenerationException(StubGenerator.EXIT_MISSING, "classpath directory not found: " + classpathDir);

        List<Path> jars = new ArrayList<>();
        try (Stream<Path> files = Files.list(classpathDir)) {
            files.filter(Files::isRegularFile).filter(path -> path.getFileName().toString().endsWith(".jar")).forEach(jars::add);
        } catch (IOException e) {
            throw new StubGenerationException(StubGenerator.EXIT_IO, "failed to list " + classpathDir + ": " + e.getMessage(), e);
        }

        jars.sort(Comparator.comparing(path -> path.getFileName().toString()));
        return jars;
    }

    public static final class JarClass {
        public final Path jar;
        public final byte[] bytes;

        public JarClass(Path jar, byte[] bytes) {
            this.jar = jar;
            this.bytes = bytes;
        }
    }

    public static JarClass findClass(List<Path> jars, String internalName) {
        String entryName = internalName + ".class";
        for (Path jar : jars) {
            try (JarFile file = new JarFile(jar.toFile())) {
                JarEntry entry = file.getJarEntry(entryName);
                if (entry == null) continue;
                try (InputStream in = file.getInputStream(entry)) {
                    return new JarClass(jar, readAllBytes(in));
                }
            } catch (IOException e) {
                throw new StubGenerationException(StubGenerator.EXIT_IO, "failed to read " + jar + ": " + e.getMessage(), e);
            }
        }
        return null;
    }

    public static boolean isServiceEntry(String name) {
        if (name == null || name.isEmpty()) return true;
        if ("META-INF/MANIFEST.MF".equalsIgnoreCase(name)) return true;
        if (name.equals("module-info.class") || name.endsWith("/module-info.class")) return true;
        if (name.startsWith(VERSIONS_PREFIX)) return true;
        return SIGNATURE.matcher(name).matches();
    }

    public static void forEachEntry(List<Path> jars, EntryVisitor visitor) {
        Set<String> seen = new HashSet<>();
        for (Path jar : jars) {
            try (JarFile file = new JarFile(jar.toFile())) {
                Enumeration<JarEntry> entries = file.entries();
                while (entries.hasMoreElements()) {
                    JarEntry entry = entries.nextElement();
                    if (entry.isDirectory()) continue;
                    String name = entry.getName();
                    if (isServiceEntry(name) || !seen.add(name)) continue;
                    try (InputStream in = file.getInputStream(entry)) {
                        visitor.visit(name, readAllBytes(in));
                    }
                }
            } catch (IOException e) {
                throw new StubGenerationException(StubGenerator.EXIT_IO, "failed to read " + jar + ": " + e.getMessage(), e);
            }
        }
    }

    private static byte[] readAllBytes(InputStream in) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        byte[] chunk = new byte[8192];
        int n;
        while ((n = in.read(chunk)) != -1) buffer.write(chunk, 0, n);
        return buffer.toByteArray();
    }

    private ByteOpsJarManager() {}
}