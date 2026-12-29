package io.byteops.premainapi;

import io.byteops.internal.asm.ClassInfo;
import io.byteops.internal.asm.ClassInfoReader;
import io.byteops.internal.exceptions.ModifyFormatException;
import io.byteops.internal.format.ModifyClass;
import io.byteops.internal.format.ModifyClassBuilder;
import io.byteops.internal.instrumentation.ClassBytes;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class AsmClassParser {
    private static final FallbackParser FALLBACK = new FallbackParser();

    public static ModifyClass parse(byte[] bytecode) {
        if (bytecode == null || bytecode.length == 0) throw new ModifyFormatException("class bytecode is empty");

        ClassInfo info;
        try {
            info = ClassInfoReader.read(bytecode);
        } catch (Throwable t) {
            throw new ModifyFormatException("failed to read class bytecode: " + t);
        }

        List<Throwable> errors = new ArrayList<>();
        ModifyClass modifyClass = new ModifyClassBuilder(parser(), errors::add).build(info, null);
        if (modifyClass == null || !errors.isEmpty()) throw failure(info, errors);
        return modifyClass;
    }

    private static io.byteops.internal.instrumentation.AsmClassParser parser() {
        io.byteops.internal.instrumentation.AsmClassParser parser = io.byteops.internal.instrumentation.AsmClassParser.getInstance();
        return parser == null ? FALLBACK : parser;
    }

    private static ModifyFormatException failure(ClassInfo info, List<Throwable> errors) {
        StringBuilder message = new StringBuilder("failed to parse @Modify class ").append(info.binaryName());
        for (Throwable error : errors) message.append("\n - ").append(error.getMessage());
        ModifyFormatException exception = new ModifyFormatException(message.toString());
        for (Throwable error : errors) exception.addSuppressed(error);
        return exception;
    }

    private AsmClassParser() {}

    private static final class FallbackParser extends io.byteops.internal.instrumentation.AsmClassParser {
        private final Map<String, ClassInfo> cache = new ConcurrentHashMap<>();
        private final Set<String> missing = ConcurrentHashMap.newKeySet();

        @Override
        public ClassInfo resolve(String internalName) {
            if (internalName == null || internalName.isEmpty()) return null;

            ClassInfo cached = cache.get(internalName);
            if (cached != null) return cached;
            if (missing.contains(internalName)) return null;

            byte[] bytes = ClassBytes.read(internalName);
            if (bytes == null) {
                missing.add(internalName);
                return null;
            }

            ClassInfo info;
            try {
                info = ClassInfoReader.read(bytes);
            } catch (Throwable t) {
                missing.add(internalName);
                return null;
            }
            cache.put(internalName, info);
            return info;
        }

        @Override
        public void clearCache() {
            cache.clear();
            missing.clear();
        }
    }
}
