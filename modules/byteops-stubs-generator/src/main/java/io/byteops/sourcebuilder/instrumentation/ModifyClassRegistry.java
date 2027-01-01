package io.byteops.sourcebuilder.instrumentation;

import io.byteops.internal.asm.ClassInfo;
import io.byteops.internal.asm.ClassInfoReader;
import io.byteops.internal.format.ModifyClass;
import io.byteops.internal.format.ModifyClassBuilder;
import io.byteops.internal.instrumentation.AsmClassParser;
import io.byteops.sourcebuilder.StubGenerationException;
import io.byteops.sourcebuilder.StubGenerator;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class ModifyClassRegistry {
    private final Map<String, List<ModifyClass>> bundles;
    private final Set<String> unlocked;

    private ModifyClassRegistry(Map<String, List<ModifyClass>> bundles, Set<String> unlocked) {
        this.bundles = bundles;
        this.unlocked = unlocked;
    }

    public static ModifyClassRegistry build(Map<String, byte[]> modifyClasses, List<String> unlock, AsmClassParser parser) {
        Map<String, List<ModifyClass>> bundles = new LinkedHashMap<>();
        if (modifyClasses != null) {
            for (Map.Entry<String, byte[]> entry : modifyClasses.entrySet()) {
                ModifyClass modifyClass = parse(entry.getKey(), entry.getValue(), parser);
                ClassInfo target = modifyClass.getTarget();
                if (target == null) throw new StubGenerationException(StubGenerator.EXIT_PARSE, "failed to parse @Modify class " + entry.getKey() + ": target class is unavailable");
                bundles.computeIfAbsent(target.internalName(), key -> new ArrayList<>()).add(modifyClass);
            }
        }
        for (Map.Entry<String, List<ModifyClass>> entry : bundles.entrySet()) entry.setValue(Collections.unmodifiableList(entry.getValue()));

        Set<String> unlocked = new LinkedHashSet<>();
        if (unlock != null) for (String name : unlock) unlocked.add(UnlockedClasses.normalize(name));

        return new ModifyClassRegistry(Collections.unmodifiableMap(bundles), Collections.unmodifiableSet(unlocked));
    }

    private static ModifyClass parse(String fqn, byte[] bytes, AsmClassParser parser) {
        ClassInfo info;
        try {
            info = ClassInfoReader.read(bytes);
        } catch (Throwable t) {
            throw new StubGenerationException(StubGenerator.EXIT_PARSE, "failed to parse @Modify class " + fqn + ": failed to read class bytecode: " + t, t);
        }

        List<Throwable> errors = new ArrayList<>();
        ModifyClass modifyClass;
        try {
            modifyClass = new ModifyClassBuilder(parser, errors::add).build(info, null);
        } catch (Throwable t) {
            errors.add(t);
            modifyClass = null;
        }
        if (modifyClass == null || !errors.isEmpty()) {
            StringBuilder message = new StringBuilder("failed to parse @Modify class ").append(info.binaryName());
            for (Throwable error : errors) message.append("\n - ").append(error.getMessage());
            throw new StubGenerationException(StubGenerator.EXIT_PARSE, message.toString());
        }
        return modifyClass;
    }

    public Map<String, List<ModifyClass>> bundles() {
        return bundles;
    }

    public List<ModifyClass> bundlesFor(String internalName) {
        List<ModifyClass> list = bundles.get(internalName);
        return list == null ? Collections.emptyList() : list;
    }

    public Set<String> unlocked() {
        return unlocked;
    }

    public int bundleCount() {
        int count = 0;
        for (List<ModifyClass> list : bundles.values()) count += list.size();
        return count;
    }

    public boolean isTarget(String internalName) {
        return bundles.containsKey(internalName);
    }

    public boolean isUnlocked(String internalName) {
        return unlocked.contains(internalName);
    }
}
