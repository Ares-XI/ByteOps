package io.byteops.shadow;

import io.byteops.internal.InternalBootManager;
import io.byteops.internal.exceptions.ModifyInternalException;
import io.byteops.internal.instrumentation.FormatModifyTransformer;
import io.byteops.internal.util.ClassLoaderExtend;
import org.jetbrains.annotations.ApiStatus;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.lang.instrument.ClassFileTransformer;
import java.net.URL;
import java.nio.file.Files;
import java.util.Locale;

@ApiStatus.Internal
public abstract class ShadowUtils {
    public static final Class<?> SHADOW_CLASS_LOADER = ShadowClassLoader.class;
    public static final Class<?> SHADOW_JSON_PARSER = ShadowJsonParser.class;
    public static final Class<?> SHADOW_CACHE_REGISTRY = ShadowCacheRegistry.class;
    public static final Class<?> SHADOW_MODIFY_TRANSFORMER = ShadowModifyTransformer.class;
    public static final Class<?> SHADOW_CLASS_PARSER = ShadowClassParser.class;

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
        ShadowClassParser.init();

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
            } catch (IllegalStateException | SecurityException ignored) {}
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

        try {
            ShadowClassParser.instance.clearCache();
        } catch (Throwable t) {
            printStream().println("[WARN]: failed to clear class parser cache: " + t);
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
        String arch = nativeArch();
        if (arch == null) {
            printStream().println("[WARN]: native library is not loaded: unsupported architecture " + System.getProperty("os.arch"));
            return;
        }
        String osExt = osName.substring(osName.lastIndexOf("."));

        String resourcePath = "native/class-loader-library-" + arch + osExt;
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

        String checksumProblem = ClassLoaderExtend.check(loader, resourcePath, libraryBytes);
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
            } catch (IOException ignored) {}
            printStream().println("[WARN]: native library is not loaded: " + resourcePath + " failed to load: " + t);
            return;
        }
        file.deleteOnExit();
    }

    /**
     * Bundled binaries exist only for x86/x64: on arm64 (Apple Silicon, Linux ARM) {@code sun.arch.data.model}
     * is still 64 and the x64 library would be picked and fail inside {@code System.load}, so unsupported
     * architectures are rejected before the load. Returns {@code null} when {@code osArch} is not x86/x64.
     */
    static String nativeArch(String osArch, String dataModel) {
        if (osArch == null) return null;
        String arch = osArch.toLowerCase(Locale.ROOT);
        boolean x86 = arch.equals("amd64") || arch.equals("x86_64") || arch.equals("x64")
                || arch.equals("x86") || arch.equals("i386") || arch.equals("i486")
                || arch.equals("i586") || arch.equals("i686");
        if (!x86) return null;
        return "32".equals(dataModel) ? "x86" : "x64";
    }

    private static String nativeArch() {
        return nativeArch(System.getProperty("os.arch"), System.getProperty("sun.arch.data.model"));
    }
}