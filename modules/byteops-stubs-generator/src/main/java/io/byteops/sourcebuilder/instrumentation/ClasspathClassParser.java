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

/**
 * {@link AsmClassParser} for the stub generator: resolves class bytecode from the generator inputs
 * instead of the running JVM (the runtime agent parser does not exist in the generator process,
 * and the modify class usually references classes of the project itself).
 *
 * <p>Lookup order: {@code modifyClassesDir} (freshly compiled modify classes and the project
 * sources javac compiled implicitly) → {@code projectClassesDir} → jars of {@code classpathDir}.
 */
public final class ClasspathClassParser extends AsmClassParser {
    private final Path modifyClassesDir;
    private final Path projectClassesDir;
    private final List<Path> jars;
    private final Map<String, ClassInfo> cache = new ConcurrentHashMap<>();
    private final Set<String> missing = ConcurrentHashMap.newKeySet();

    /**
     * @param modifyClassesDir directory with the compiled {@code @Modify} classes
     * @param projectClassesDir directory with the compiled project classes (may be {@code null})
     * @param jars dependency jars, lookup order
     */
    public ClasspathClassParser(Path modifyClassesDir, Path projectClassesDir, List<Path> jars) {
        this.modifyClassesDir = modifyClassesDir;
        this.projectClassesDir = projectClassesDir;
        this.jars = jars;
    }

    @Override
    public ClassInfo resolve(String internalName) {
        if (internalName == null || internalName.isEmpty()) {
            return null;
        }

        ClassInfo cached = cache.get(internalName);
        if (cached != null) {
            return cached;
        }
        if (missing.contains(internalName)) {
            return null;
        }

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

    /**
     * Publishes this parser as {@code AsmClassParser.getInstance()} — the slot the runtime fills
     * with {@code ShadowClassParser}. {@code ModifyValidator} and {@code InterfaceImplementation}
     * resolve classes through that static instance, so the registration makes the validation and
     * the interface checks of the generator work like the runtime agent (the superclass/interface
     * chain is resolved from the generator inputs).
     *
     * @throws StubGenerationException with {@link StubGenerator#EXIT_IO} when the registration fails
     */
    public ClasspathClassParser install() {
        try {
            Field field = AsmClassParser.class.getDeclaredField("instance");
            field.setAccessible(true);
            field.set(null, this);
        } catch (ReflectiveOperationException | RuntimeException e) {
            throw new StubGenerationException(StubGenerator.EXIT_IO,
                    "failed to install the class parser: " + e, e);
        }
        return this;
    }

    private byte[] read(String internalName) {
        byte[] bytes = readFromDirectory(modifyClassesDir, internalName);
        if (bytes != null) {
            return bytes;
        }
        bytes = readFromDirectory(projectClassesDir, internalName);
        if (bytes != null) {
            return bytes;
        }
        ByteOpsJarManager.JarClass found = ByteOpsJarManager.findClass(jars, internalName);
        return found == null ? null : found.bytes();
    }

    private static byte[] readFromDirectory(Path directory, String internalName) {
        if (directory == null) {
            return null;
        }
        Path file = directory.resolve(internalName + ".class");
        if (!Files.isRegularFile(file)) {
            return null;
        }
        try {
            return Files.readAllBytes(file);
        } catch (IOException e) {
            return null;
        }
    }
}
