package io.byteops.internal.util;

import io.byteops.internal.exceptions.ModifyInternalException;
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

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@code native/checksums.properties} must match the bundled binaries: a rebuilt library without a
 * manifest update has to fail the check instead of being loaded.
 */
class NativeChecksumsTest {
    private static final ClassLoader LOADER = NativeChecksumsTest.class.getClassLoader();

    @Test
    void computesKnownSha256() {
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
                NativeChecksums.sha256("abc".getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void manifestMatchesEveryBundledLibrary() throws Exception {
        for (String path : bundledLibraries()) {
            byte[] bytes = read(path);
            assertEquals(NativeChecksums.sha256(bytes), NativeChecksums.expected(LOADER, path), "checksums.properties is stale for " + path);
            assertDoesNotThrow(() -> NativeChecksums.verify(LOADER, path, bytes));
        }
    }

    @Test
    void manifestHasNoStaleEntries() throws Exception {
        Set<String> names = new HashSet<>();
        for (String path : bundledLibraries()) names.add(path.substring(path.lastIndexOf('/') + 1));
        assertEquals(names, manifestNames());
    }

    @Test
    void verifyRejectsTamperedLibrary() throws Exception {
        String path = "native/class-loader-library-x64.dll";
        byte[] tampered = read(path);
        tampered[tampered.length - 1] ^= 0x01;

        ModifyInternalException e = assertThrows(ModifyInternalException.class, () -> NativeChecksums.verify(LOADER, path, tampered));
        assertTrue(e.getMessage().contains("checksum mismatch"), e.getMessage());
    }

    @Test
    void missingEntryIsRejected() {
        ModifyInternalException e = assertThrows(ModifyInternalException.class,
                () -> NativeChecksums.expected(LOADER, "native/class-loader-library-arm64.so"));
        assertTrue(e.getMessage().contains("checksum is missing"), e.getMessage());
    }

    @Test
    void missingManifestIsRejected() {
        ClassLoader withoutResources = new ClassLoader(null) {
        };
        ModifyInternalException e = assertThrows(ModifyInternalException.class,
                () -> NativeChecksums.expected(withoutResources, "native/class-loader-library-x64.dll"));
        assertTrue(e.getMessage().contains("manifest not found"), e.getMessage());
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

    private static Set<String> manifestNames() throws IOException {
        Properties properties = new Properties();
        try (InputStream input = LOADER.getResourceAsStream(NativeChecksums.MANIFEST)) {
            assertNotNull(input, NativeChecksums.MANIFEST);
            properties.load(input);
        }
        return properties.stringPropertyNames();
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
