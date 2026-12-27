package io.byteops.shadow;

import io.byteops.internal.InternalBootManager;
import io.byteops.internal.exceptions.ModifyInternalException;
import io.byteops.internal.instrumentation.FormatModifyTransformer;
import io.byteops.internal.util.ClassLoaderExtend;
import io.byteops.internal.util.NativeChecksums;
import org.jetbrains.annotations.ApiStatus;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.lang.instrument.ClassFileTransformer;
import java.net.URL;
import java.nio.file.Files;

@ApiStatus.Internal
public abstract class ShadowUtils {
    public static final Class<?> SHADOW_CLASS_LOADER = ShadowClassLoader.class;
    public static final Class<?> SHADOW_JSON_PARSER = ShadowJsonParser.class;
    public static final Class<?> SHADOW_CACHE_REGISTRY = ShadowCacheRegistry.class;
    public static final Class<?> SHADOW_MODIFY_TRANSFORMER = ShadowModifyTransformer.class;

    private static volatile boolean isLocked = false;
    private static volatile Thread shutdownHook;

    protected synchronized void initAll(File[] libraries) {
        if(notEqualInstance()) return;
        if(isLocked) return;

        File[] currentLibraries = new File[]{};
        if(libraries != null) currentLibraries = libraries;
        if(currentLibraries.length == 0) InternalBootManager.getInstance().getPrintStream().println("[WARN]: libraries is empty");

        ShadowClassLoader.init();
        ShadowJsonParser.init();
        ShadowCacheRegistry.init();
        ShadowModifyTransformer.init();

        registerLibraries(currentLibraries);

        registerNatives();
        registerClose();

        ShadowCacheRegistry.instance.loadCache();
        isLocked = true;
    }

    protected synchronized void shutdownAll() {
        if(notEqualInstance()) return;

        Thread hook = shutdownHook;
        if(hook != null) {
            try {
                Runtime.getRuntime().removeShutdownHook(hook);
            } catch (IllegalStateException | SecurityException ignored) {
                // JVM is already shutting down or hooks are not removable.
            }
            shutdownHook = null;
        }

        try {
            ShadowCacheRegistry.instance.clearCache();
        } catch (Throwable t) {
            printStream().println("[WARN]: failed to clear cache: " + t);
        }

        try {
            ShadowClassLoader.instance.close();
        } catch (Throwable t) {
            printStream().println("[WARN]: failed to close class loader: " + t);
        }

        FormatModifyTransformer.clearRuntimeState();
        isLocked = false;
    }

    protected ClassFileTransformer getTransformer() {
        if(notEqualInstance()) return null;
        return ShadowModifyTransformer.instance;
    }

    private boolean notEqualInstance() {
        return !getClass().equals(InternalBootManager.class);
    }

    private PrintStream printStream() {
        PrintStream stream = InternalBootManager.getInstance().getPrintStream();
        return stream == null ? System.out : stream;
    }

    private void registerLibraries(File[] files) {
        for(File file: files) {
            try {
                ShadowClassLoader.instance.registerJar(file);
            } catch (Exception e) {
                e.printStackTrace(printStream());
            }
        }
    }

    private void registerClose() {
        Thread hook = new Thread(() -> {
            try {
                ShadowCacheRegistry.instance.clearCache();
            } catch (Throwable t) {
                t.printStackTrace(printStream());
            }
            try {
                ShadowClassLoader.instance.close();
            } catch (Throwable t) {
                t.printStackTrace(printStream());
            }
        });
        shutdownHook = hook;
        Runtime.getRuntime().addShutdownHook(hook);
    }

    private void registerNatives() {
        String osName = System.mapLibraryName("class-loader-library");
        String dataModel = System.getProperty("sun.arch.data.model");
        String osBit = "32".equals(dataModel) ? "x86" : "x64";
        String osExt = osName.substring(osName.lastIndexOf("."));

        String resourcePath = "native/class-loader-library-" + osBit + osExt;
        ClassLoader loader = ClassLoaderExtend.class.getClassLoader();
        URL url = loader == null ? ClassLoader.getSystemResource(resourcePath) : loader.getResource(resourcePath);

        if(url == null) throw new ModifyInternalException("resource not found: " + resourcePath);

        byte[] libraryBytes;
        try (InputStream is = url.openStream()) {
            java.io.ByteArrayOutputStream buffer = new java.io.ByteArrayOutputStream();
            byte[] chunk = new byte[8192];
            int read;
            while ((read = is.read(chunk)) != -1) buffer.write(chunk, 0, read);
            libraryBytes = buffer.toByteArray();
        } catch (IOException e) {
            throw new ModifyInternalException(e);
        }

        String checksumProblem = NativeChecksums.check(loader, resourcePath, libraryBytes);
        if (checksumProblem != null) {
            printStream().println("[WARN]: native library is not loaded: " + checksumProblem);
            return;
        }

        File file;
        try {
            file = File.createTempFile(osName.substring(0, osName.lastIndexOf(".")), osExt);
            Files.write(file.toPath(), libraryBytes);
        } catch (IOException e) {
            throw new ModifyInternalException(e);
        }

        try {
            System.load(file.toPath().toString());
        } catch (Throwable t) {
            try {
                Files.deleteIfExists(file.toPath());
            } catch (IOException ignored) {
                // Best effort: the original load failure is what the caller has to see.
            }
            throw t;
        }
        file.deleteOnExit();
    }
}