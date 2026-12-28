package io.byteops.shadow;

import fixtures.MarkerTargets;
import io.byteops.internal.asm.ClassInfo;
import io.byteops.internal.exceptions.ModifyFormatException;
import io.byteops.internal.instrumentation.AsmClassParser;
import io.byteops.internal.instrumentation.JarClassLoader;
import io.byteops.internal.instrumentation.TestJarClassLoader;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The class parser reads metadata from bytes only: classes registered in the jar class loader first, then
 * system resources (JDK classes) - nothing is loaded.
 */
class ShadowClassParserTest {
    @BeforeAll
    static void installParser() {
        ShadowClassParser.init();
    }

    @Test
    void resolvesClassFromSystemResourcesAndCachesIt() {
        ClassInfo info = AsmClassParser.getInstance().resolve("fixtures/MarkerTargets");
        assertNotNull(info);
        assertEquals("fixtures/MarkerTargets", info.internalName());
        assertSame(info, AsmClassParser.getInstance().resolve("fixtures/MarkerTargets"), "parsed metadata is cached");
        assertNotNull(AsmClassParser.getInstance().resolve("java/lang/Object"), "JDK class is read from system resources");
    }

    @Test
    void returnsNullForUnknownClass() {
        assertNull(AsmClassParser.getInstance().resolve("fixtures/DoesNotExist"));
        assertNull(AsmClassParser.getInstance().resolve(null));
        assertNull(AsmClassParser.getInstance().resolve(""));
    }

    @Test
    void resolveOrThrowReportsTheMissingClass() {
        ModifyFormatException error = assertThrows(ModifyFormatException.class,
                () -> AsmClassParser.getInstance().resolveOrThrow("fixtures/DoesNotExist", "@Modify target"));
        assertTrue(error.getMessage().contains("fixtures.DoesNotExist"), error.getMessage());
        assertTrue(error.getMessage().contains("@Modify target"), error.getMessage());
    }

    @Test
    void parsesBytesWithoutAnyClassLoading() throws Exception {
        byte[] bytecode = readFixtureBytes();
        ClassInfo info = AsmClassParser.getInstance().parse(bytecode);
        assertEquals("fixtures/MarkerTargets", info.internalName());
        assertNotNull(info.field("privateField"));
    }

    @Test
    void readsClassFromJarClassLoaderBeforeSystemResources() throws Exception {
        Path jarFile = Files.createTempFile("byteops-parser-tests", ".jar");
        try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(jarFile))) {
            out.putNextEntry(new JarEntry("extra/FromJar.class"));
            out.write(readFixtureBytes());
            out.closeEntry();
        }

        TestJarClassLoader loader = new TestJarClassLoader();
        loader.addJar(jarFile.toFile());
        Field instance = JarClassLoader.class.getDeclaredField("instance");
        instance.setAccessible(true);
        instance.set(null, loader);
        try {
            ClassInfo info = AsmClassParser.getInstance().resolve("extra/FromJar");
            assertNotNull(info, "bytecode comes from the registered jar, even though the class is not on the class path");
            assertEquals("fixtures/MarkerTargets", info.internalName());
            assertFalse(loader.isLoaded("extra.FromJar"), "the class itself was never defined");
        } finally {
            instance.set(null, null);
            loader.close();
            Files.deleteIfExists(jarFile);
        }
    }

    private static byte[] readFixtureBytes() throws Exception {
        try (InputStream is = MarkerTargets.class.getResourceAsStream("/" + MarkerTargets.class.getName().replace('.', '/') + ".class")) {
            java.io.ByteArrayOutputStream buffer = new java.io.ByteArrayOutputStream();
            byte[] data = new byte[4096];
            int read;
            while ((read = is.read(data, 0, data.length)) != -1) buffer.write(data, 0, read);
            return buffer.toByteArray();
        }
    }
}
