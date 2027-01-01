package io.byteops.sourcebuilder.instrumentation;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import io.byteops.internal.util.ModifyConfigFormat;
import io.byteops.sourcebuilder.StubGenerationException;
import io.byteops.sourcebuilder.StubGenerator;

import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

public final class ByteOpsConfigParser {
    private static final Gson GSON = new Gson();

    public static ModifyConfigFormat parse(File file) {
        if (file == null) throw new StubGenerationException(StubGenerator.EXIT_CONFIG, "config file is null");
        if (!file.isFile()) throw new StubGenerationException(StubGenerator.EXIT_CONFIG, "config file not found: " + file.getAbsolutePath());

        ModifyConfigFormat parsed;
        try (Reader reader = new InputStreamReader(Files.newInputStream(file.toPath()), StandardCharsets.UTF_8)) {
            parsed = GSON.fromJson(reader, ModifyConfigFormat.class);
        } catch (JsonParseException | IOException e) {
            throw new StubGenerationException(StubGenerator.EXIT_CONFIG, "failed to parse ByteOps config " + file.getAbsolutePath() + ": " + e.getMessage(), e);
        }
        if (parsed == null) throw new StubGenerationException(StubGenerator.EXIT_CONFIG, "ByteOps config is empty: " + file.getAbsolutePath());

        ModifyConfigFormat config = new ModifyConfigFormat();
        config.modify = normalize(parsed.modify, "modify", file);
        config.unlock = normalize(parsed.unlock, "unlock", file);
        config.classpath = new ArrayList<>();
        return config;
    }

    private static List<String> normalize(List<String> entries, String field, File file) {
        List<String> result = new ArrayList<>();
        if (entries == null) return result;
        for (String entry : entries) {
            String name = entry == null ? "" : entry.trim();
            if (name.isEmpty()) throw new StubGenerationException(StubGenerator.EXIT_CONFIG, "empty entry in '" + field + "' list of " + file.getAbsolutePath());
            if (!result.contains(name)) result.add(name);
        }
        return result;
    }

    private ByteOpsConfigParser() {}
}
