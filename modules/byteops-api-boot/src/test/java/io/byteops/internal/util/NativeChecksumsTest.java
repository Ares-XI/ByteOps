package io.byteops.internal.util;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Properties;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@code native/checksums.properties} must match the bundled binaries: a rebuilt library without a
 * manifest update is reported by {@link ClassLoaderExtend#check} and the caller skips the load.
 */
class NativeChecksumsTest {
    private static final ClassLoader LOADER = NativeChecksumsTest.class.getClassLoader();

    @Test
    void computesKnownSha256() {
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
                ClassLoaderExtend.sha256("abc".getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void manifestMatchesEveryBundledLibrary() throws Exception {
        for (String path : bundledLibraries()) {
            byte[] bytes = read(path);
            assertEquals(ClassLoaderExtend.sha256(bytes), manifestDigest(path), "checksums.properties is stale for " + path);
            assertNull(ClassLoaderExtend.check(LOADER, path, bytes), "checksum check must pass for " + path);
        }
    }

    @Test
    void manifestHasNoStaleEntries() throws Exception {
        Set<String> names = new HashSet<>();
        for (String path : bundledLibraries()) names.add(path.substring(path.lastIndexOf('/') + 1));
        assertEquals(names, manifest().stringPropertyNames());
    }

    @Test
    void checkReportsTamperedLibrary() throws Exception {
        String path = "native/class-loader-library-x64.dll";
        byte[] tampered = read(path);
        tampered[tampered.length - 1] ^= 0x01;

        String problem = ClassLoaderExtend.check(LOADER, path, tampered);

        assertNotNull(problem);
        assertTrue(problem.contains("checksum mismatch"), problem);
    }

    @Test
    void checkReportsMissingEntry() {
        String problem = ClassLoaderExtend.check(LOADER, "native/class-loader-library-arm64.so", new byte[1]);

        assertNotNull(problem);
        assertTrue(problem.contains("checksum is missing"), problem);
    }

    @Test
    void checkReportsMissingManifest() {
        ClassLoader withoutResources = new ClassLoader(null) {
        };

        String problem = ClassLoaderExtend.check(withoutResources, "native/class-loader-library-x64.dll", new byte[1]);

        assertNotNull(problem);
        assertTrue(problem.contains("manifest not found"), problem);
    }

    private static List<String> bundledLibraries() {
        List<String> paths = new ArrayList<>();
        for (String arch : Arrays.asList("x86", "x64")) {
            for (String extension : Arrays.asList("dll", "dylib", "so")) {
                paths.add("native/class-loader-library-" + arch + "." + extension);
            }
        }
        return paths;
    }

    private static String manifestDigest(String path) throws IOException {
        return manifest().getProperty(path.substring(path.lastIndexOf('/') + 1));
    }

    private static Properties manifest() throws IOException {
        Properties properties = new Properties();
        try (InputStream input = LOADER.getResourceAsStream(ClassLoaderExtend.MANIFEST)) {
            assertNotNull(input, ClassLoaderExtend.MANIFEST);
            properties.load(input);
        }
        return properties;
    }

    private static byte[] read(String path) throws IOException {
        try (InputStream input = LOADER.getResourceAsStream(path)) {
            assertNotNull(input, path);
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
            return output.toByteArray();
        }
    }
}
