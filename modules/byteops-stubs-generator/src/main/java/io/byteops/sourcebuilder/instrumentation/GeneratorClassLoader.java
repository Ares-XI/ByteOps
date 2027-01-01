package io.byteops.sourcebuilder.instrumentation;

import io.byteops.internal.instrumentation.JarClassLoader;
import io.byteops.sourcebuilder.StubGenerationException;
import io.byteops.sourcebuilder.StubGenerator;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.stream.Stream;

public final class GeneratorClassLoader extends JarClassLoader {
    private static final String INSTANCE_FIELD = "instance";

    public static GeneratorClassLoader install(Map<String, byte[]> modifyClasses, Path modifyClassesDir) {
        GeneratorClassLoader loader = new GeneratorClassLoader();
        loader.cache(modifyClasses, modifyClassesDir);
        try {
            Field field = JarClassLoader.class.getDeclaredField(INSTANCE_FIELD);
            field.setAccessible(true);
            field.set(null, loader);
        } catch (ReflectiveOperationException | RuntimeException e) {
            throw new StubGenerationException(StubGenerator.EXIT_IO, "failed to install the generator class loader: " + e, e);
        }
        return loader;
    }

    private void cache(Map<String, byte[]> modifyClasses, Path modifyClassesDir) {
        if (modifyClasses != null) byteCache.putAll(modifyClasses);
        if (modifyClassesDir == null || !Files.isDirectory(modifyClassesDir)) return;
        try (Stream<Path> files = Files.walk(modifyClassesDir)) {
            files.filter(Files::isRegularFile).filter(path -> path.getFileName().toString().endsWith(".class")).forEach(path -> cacheFile(path, modifyClassesDir));
        } catch (IOException e) {
            throw new StubGenerationException(StubGenerator.EXIT_IO, "failed to read modify classes from " + modifyClassesDir + ": " + e.getMessage(), e);
        }
    }

    private void cacheFile(Path file, Path modifyClassesDir) {
        String relative = modifyClassesDir.relativize(file).toString().replace(File.separatorChar, '/');
        String binaryName = relative.substring(0, relative.length() - ".class".length()).replace('/', '.');
        if (byteCache.containsKey(binaryName)) return;
        try {
            byteCache.put(binaryName, Files.readAllBytes(file));
        } catch (IOException e) {
            StubGenerator.warn("failed to read compiled modify class " + binaryName + ": " + e.getMessage());
        }
    }

    private GeneratorClassLoader() {
        super();
    }
}
