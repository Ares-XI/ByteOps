package io.byteops.sourcebuilder.instrumentation;

import io.byteops.internal.asm.ClassInfo;
import io.byteops.internal.asm.ClassInfoReader;
import io.byteops.internal.instrumentation.AsmClassParser;
import io.byteops.sourcebuilder.StubGenerationException;
import io.byteops.sourcebuilder.StubGenerator;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class ClasspathClassParser extends AsmClassParser {
    private final Path modifyClassesDir;
    private final Path projectClassesDir;
    private final List<Path> jars;
    private final Map<String, ClassInfo> cache = new ConcurrentHashMap<>();
    private final Set<String> missing = ConcurrentHashMap.newKeySet();

    public ClasspathClassParser(Path modifyClassesDir, Path projectClassesDir, List<Path> jars) {
        this.modifyClassesDir = modifyClassesDir;
        this.projectClassesDir = projectClassesDir;
        this.jars = jars;
    }

    @Override
    public ClassInfo resolve(String internalName) {
        if (internalName == null || internalName.isEmpty()) return null;

        ClassInfo cached = cache.get(internalName);
        if (cached != null) return cached;
        if (missing.contains(internalName)) return null;

        byte[] bytes = read(internalName);
        if (bytes == null) {
            missing.add(internalName);
            return null;
        }

        ClassInfo info;
        try {
            info = ClassInfoReader.read(bytes);
        } catch (Throwable t) {
            missing.add(internalName);
            return null;
        }
        cache.put(internalName, info);
        return info;
    }

    @Override
    public void clearCache() {
        cache.clear();
        missing.clear();
    }

    public ClasspathClassParser install() {
        try {
            Field field = AsmClassParser.class.getDeclaredField("instance");
            field.setAccessible(true);
            field.set(null, this);
        } catch (ReflectiveOperationException | RuntimeException e) {
            throw new StubGenerationException(StubGenerator.EXIT_IO, "failed to install the class parser: " + e, e);
        }
        return this;
    }

    private byte[] read(String internalName) {
        byte[] bytes = readFromDirectory(modifyClassesDir, internalName);
        if (bytes != null) return bytes;
        bytes = readFromDirectory(projectClassesDir, internalName);
        if (bytes != null) return bytes;
        ByteOpsJarManager.JarClass found = ByteOpsJarManager.findClass(jars, internalName);
        return found == null ? null : found.bytes;
    }

    private static byte[] readFromDirectory(Path directory, String internalName) {
        if (directory == null) return null;
        Path file = directory.resolve(internalName + ".class");
        if (!Files.isRegularFile(file)) return null;
        try {
            return Files.readAllBytes(file);
        } catch (IOException e) {
            return null;
        }
    }
}
