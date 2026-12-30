package io.byteops.sourcebuilder.instrumentation;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

public final class ByteOpsJarManager {
    public static List<File> getFiles(String sourcesPath) {
        String[] entries = sourcesPath.split(File.pathSeparator);
        List<File> sourceFiles = new ArrayList<>();

        for (String entry : entries) {
            if (entry.isEmpty()) continue;
            File f = new File(entry);
            if (f.exists()) {
                sourceFiles.add(f);
            } else {
                System.err.println("Warning: sources entry not found: " + f);
            }
        }

        for (File f : sourceFiles) {
            if (f.isDirectory()) {
                // директория с .java/.class — можно обойти
            } else if (f.isFile() && f.getName().endsWith(".jar")) {
                // JAR с исходниками — открыть как ZipFile / JarFile
            }
        }

        return sourceFiles;
    }

    private ByteOpsJarManager() {}
}
