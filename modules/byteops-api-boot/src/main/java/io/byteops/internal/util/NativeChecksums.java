package io.byteops.internal.util;

import io.byteops.internal.exceptions.ModifyInternalException;
import org.jetbrains.annotations.ApiStatus;

import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;
import java.util.Properties;

/**
 * SHA-256 integrity check for the bundled native libraries.
 *
 * <p>Digests live in the {@code native/checksums.properties} resource, one
 * {@code <file name>=<sha-256 hex>} entry per binary. The check itself is advisory:
 * {@link #check(ClassLoader, String, byte[])} returns a description of the mismatch instead of
 * throwing, and the caller decides whether the library may be loaded.
 */
@ApiStatus.Internal
public final class NativeChecksums {
    public static final String MANIFEST = "native/checksums.properties";

    private NativeChecksums() {}

    /**
     * @param loader       class loader that provides the bundled resources, {@code null} for the system one
     * @param resourcePath full resource path, e.g. {@code native/class-loader-library-x64.dll}
     * @param libraryBytes bytes of the library that are about to be loaded
     * @return {@code null} when the bytes match the manifest, otherwise a description of the problem
     */
    public static String check(ClassLoader loader, String resourcePath, byte[] libraryBytes) {
        try {
            String expected = expected(loader, resourcePath);
            String actual = sha256(libraryBytes);
            if (expected.equals(actual)) return null;
            return "native checksum mismatch for " + resourcePath + ": expected " + expected + ", got " + actual;
        } catch (ModifyInternalException e) {
            return e.getMessage();
        }
    }

    public static String sha256(byte[] bytes) {
        try {
            return hex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new ModifyInternalException(e, "SHA-256 is not available");
        }
    }

    private static String expected(ClassLoader loader, String resourcePath) {
        String name = name(resourcePath);
        String expected = manifest(loader).getProperty(name);
        if (expected == null || expected.trim().isEmpty()) {
            throw new ModifyInternalException("native checksum is missing for " + name + " in " + MANIFEST);
        }
        return expected.trim().toLowerCase(Locale.ROOT);
    }

    private static Properties manifest(ClassLoader loader) {
        Properties properties = new Properties();
        InputStream resource = loader == null ? ClassLoader.getSystemResourceAsStream(MANIFEST) : loader.getResourceAsStream(MANIFEST);
        if (resource == null) throw new ModifyInternalException("native checksum manifest not found: " + MANIFEST);
        try (InputStream input = resource) {
            properties.load(input);
        } catch (IOException e) {
            throw new ModifyInternalException(e, "cannot read " + MANIFEST);
        }
        return properties;
    }

    private static String name(String resourcePath) {
        if (resourcePath == null || resourcePath.isEmpty()) throw new ModifyInternalException("native library path is empty");
        return resourcePath.substring(resourcePath.lastIndexOf('/') + 1);
    }

    private static String hex(byte[] bytes) {
        StringBuilder builder = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            builder.append(Character.forDigit((b >> 4) & 0xF, 16));
            builder.append(Character.forDigit(b & 0xF, 16));
        }
        return builder.toString();
    }
}
