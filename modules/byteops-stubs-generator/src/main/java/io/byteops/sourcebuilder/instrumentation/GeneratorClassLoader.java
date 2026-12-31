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

/**
 * {@link JarClassLoader} of the stub generator. The premain transformation code reads the bytecode
 * of the modify classes through {@code ClassBytes.read -> JarClassLoader.getInstance()} (to copy
 * {@code @Extend} methods/fields and {@code @Inject} bodies); in the generator process no agent is
 * started, so the loader is installed here with the modify class bytecode in its cache.
 *
 * <p>The runtime registers {@code ShadowClassLoader} in {@code JarClassLoader.instance} (the setter
 * accepts that class only), therefore the field is set reflectively — the generator runs on the
 * classpath, so no module access restrictions apply.
 */
public final class GeneratorClassLoader extends JarClassLoader {
    private static final String INSTANCE_FIELD = "instance";

    /**
     * Creates the loader with the modify classes in its byte cache and publishes it as
     * {@code JarClassLoader.getInstance()}.
     *
     * @param modifyClasses    fqn -> classfile bytes of the compiled {@code @Modify} classes
     * @param modifyClassesDir directory with the compiled {@code @Modify} classes: inner classes,
     *                         lambdas and the project sources javac compiled implicitly
     * @throws StubGenerationException with {@link StubGenerator#EXIT_IO} when the cache cannot be
     *                                 filled or the loader cannot be installed
     */
    public static GeneratorClassLoader install(Map<String, byte[]> modifyClasses, Path modifyClassesDir) {
        GeneratorClassLoader loader = new GeneratorClassLoader();
        loader.cache(modifyClasses, modifyClassesDir);
        try {
            Field field = JarClassLoader.class.getDeclaredField(INSTANCE_FIELD);
            field.setAccessible(true);
            field.set(null, loader);
        } catch (ReflectiveOperationException | RuntimeException e) {
            throw new StubGenerationException(StubGenerator.EXIT_IO,
                    "failed to install the generator class loader: " + e, e);
        }
        return loader;
    }

    private void cache(Map<String, byte[]> modifyClasses, Path modifyClassesDir) {
        if (modifyClasses != null) {
            for (Map.Entry<String, byte[]> entry : modifyClasses.entrySet()) {
                byteCache.put(entry.getKey(), entry.getValue());
            }
        }
        if (modifyClassesDir == null || !Files.isDirectory(modifyClassesDir)) {
            return;
        }
        try (Stream<Path> files = Files.walk(modifyClassesDir)) {
            files.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(".class"))
                    .forEach(path -> cacheFile(path, modifyClassesDir));
        } catch (IOException e) {
            throw new StubGenerationException(StubGenerator.EXIT_IO,
                    "failed to read modify classes from " + modifyClassesDir + ": " + e.getMessage(), e);
        }
    }

    private void cacheFile(Path file, Path modifyClassesDir) {
        String relative = modifyClassesDir.relativize(file).toString().replace(File.separatorChar, '/');
        String binaryName = relative.substring(0, relative.length() - ".class".length()).replace('/', '.');
        if (byteCache.containsKey(binaryName)) {
            return;
        }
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
