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

    @Test
    void bundledLibrariesAreValidNativeImages() throws Exception {
        for (String path : bundledLibraries()) {
            byte[] bytes = read(path);
            assertNull(nativeImageProblem(bytes), path + " is not a valid native image");
            assertEquals(path.contains("-x64.") ? 0x8664 : 0x014C, peMachine(bytes), path + " has a wrong machine type");
        }
    }

    @Test
    void textReencodedLibraryIsRejected() throws Exception {
        byte[] mangled = textReencoded(read("native/class-loader-library-x64.dll"));

        assertNotNull(nativeImageProblem(mangled));
        assertTrue(nativeImageProblem(mangled).contains("PE header"), nativeImageProblem(mangled));
    }

    /** Ресурсы, прочитанные и записанные как текст UTF-8: каждый байт >= 0x80 превращается в U+FFFD. */
    private static byte[] textReencoded(byte[] bytes) {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        for (byte b : bytes) {
            if ((b & 0xFF) >= 0x80) {
                output.write(0xEF);
                output.write(0xBF);
                output.write(0xBD);
            } else {
                output.write(b);
            }
        }
        return output.toByteArray();
    }

    /**
     * Формат образа: PE (Windows), ELF (Linux) или Mach-O (macOS). Хеш ловит подмену файла, но не порчу:
     * перегенерированный по испорченным байтам манифест проходит проверку SHA-256, а {@code System.load}
     * падает с {@code Can't load this .dll (machine code=...)} — поэтому заголовок проверяется отдельно.
     */
    private static String nativeImageProblem(byte[] bytes) {
        if (bytes.length < 0x40) return "native image is too small: " + bytes.length + " bytes";
        if (bytes[0] == 'M' && bytes[1] == 'Z') return peProblem(bytes);
        if (bytes[0] == 0x7F && bytes[1] == 'E' && bytes[2] == 'L' && bytes[3] == 'F') {
            int elfClass = bytes[4] & 0xFF;
            return elfClass == 1 || elfClass == 2 ? null : "unknown ELF class " + elfClass;
        }
        int magic = littleEndianInt(bytes, 0);
        if (magic == 0xFEEDFACE || magic == 0xFEEDFACF || magic == 0xCEFAEDFE || magic == 0xCFFAEDFE || magic == 0xCAFEBABE) return null;
        return "unknown native image magic";
    }

    private static String peProblem(byte[] bytes) {
        int peOffset = littleEndianInt(bytes, 0x3C);
        if (peOffset < 0x40 || peOffset + 6 > bytes.length) return "broken PE header (e_lfanew=" + peOffset + ")";
        if (bytes[peOffset] != 'P' || bytes[peOffset + 1] != 'E' || bytes[peOffset + 2] != 0 || bytes[peOffset + 3] != 0) {
            return "missing PE signature";
        }
        int machine = littleEndianShort(bytes, peOffset + 4);
        if (machine != 0x8664 && machine != 0x014C) return "unknown PE machine 0x" + Integer.toHexString(machine);
        return null;
    }

    private static int peMachine(byte[] bytes) {
        return littleEndianShort(bytes, littleEndianInt(bytes, 0x3C) + 4);
    }

    private static int littleEndianInt(byte[] bytes, int offset) {
        return (bytes[offset] & 0xFF) | (bytes[offset + 1] & 0xFF) << 8 | (bytes[offset + 2] & 0xFF) << 16 | (bytes[offset + 3] & 0xFF) << 24;
    }

    private static int littleEndianShort(byte[] bytes, int offset) {
        return (bytes[offset] & 0xFF) | (bytes[offset + 1] & 0xFF) << 8;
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
