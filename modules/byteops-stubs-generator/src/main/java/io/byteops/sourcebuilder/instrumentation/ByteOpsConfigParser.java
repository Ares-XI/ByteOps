package io.byteops.sourcebuilder.instrumentation;

import com.google.gson.Gson;
import com.google.gson.JsonIOException;
import com.google.gson.JsonSyntaxException;
import io.byteops.internal.InternalBootManager;
import io.byteops.internal.util.ModifyConfigFormat;

import java.io.*;
import java.nio.charset.StandardCharsets;

public final class ByteOpsConfigParser {
    private static final Gson GSON = new Gson();

    public synchronized static ModifyConfigFormat parse(File file)  {
        if (file != null) {
            try (InputStream is = new FileInputStream(file); Reader reader = new InputStreamReader(is, StandardCharsets.UTF_8)) {
                return GSON.fromJson(reader, ModifyConfigFormat.class);
            } catch (JsonIOException | JsonSyntaxException | IOException | SecurityException e) {
                e.printStackTrace(InternalBootManager.getInstance().getPrintStream());
            }
        }
        return null;
    }
}
