package io.byteops.shadow;

import io.byteops.internal.InternalBootManager;
import io.byteops.internal.asm.ClassInfo;
import io.byteops.internal.exceptions.ModifyFormatException;
import io.byteops.internal.exceptions.ModifyInternalException;
import io.byteops.internal.format.ModifyClass;
import io.byteops.internal.format.ModifyClassBuilder;
import io.byteops.internal.format.data.ProvideField;
import io.byteops.internal.format.data.ProvideMethod;
import io.byteops.internal.format.functional.ExtendConstructor;
import io.byteops.internal.format.functional.ExtendField;
import io.byteops.internal.format.functional.ExtendMethod;
import io.byteops.internal.format.functional.InterfaceImplementation;
import io.byteops.internal.format.functional.inject.InjectData;
import io.byteops.internal.format.functional.inject.Injector;
import io.byteops.internal.instrumentation.AsmClassParser;
import io.byteops.internal.instrumentation.DataCacheRegistry;
import io.byteops.internal.instrumentation.JarClassLoader;
import io.byteops.internal.instrumentation.MultiJsonParser;
import io.byteops.internal.util.ModifyConfigFormat;

import java.io.PrintStream;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

final class ShadowCacheRegistry extends DataCacheRegistry {
    static final ShadowCacheRegistry instance = new ShadowCacheRegistry();

    static void init() {
        setInstance(instance);
    }

    void clearCache() {
        super.clear();
    }

    public void loadCache() {
        PrintStream out = InternalBootManager.getInstance().getPrintStream();
        List<ModifyConfigFormat> parsed;
        try {
            parsed = MultiJsonParser.getInstance().loadAllModifyConfigs();
        } catch (Throwable t) {
            t.printStackTrace(out);
            return;
        }

        if (parsed == null) return;
        out.println("Find " + parsed.size() + " " + InternalBootManager.getInstance().getJsonName() + ".json files");

        if (parsed.toArray().length != 0) {
            out.println("Start parsing");
            if (InternalBootManager.getInstance().isLogParser()) out.println();
        } else {
            out.println("Skip parsing");
            return;
        }

        AsmClassParser parser = AsmClassParser.getInstance();
        if (parser == null) {
            new ModifyInternalException("class parser is not initialized").printStackTrace(out);
            return;
        }
        ModifyClassBuilder builder = new ModifyClassBuilder(parser, error -> error.printStackTrace(out));

        Set<String> parsedModifyClasses = new HashSet<>();

        for (ModifyConfigFormat format : parsed) {
            if (format == null) continue;
            List<String> classpath = format.classpath == null ? Collections.emptyList() : format.classpath;
            List<String> modify = format.modify == null ? Collections.emptyList() : format.modify;

            for (String path : classpath) {
                if (path == null) continue;
                try {
                    ShadowClassLoader.instance.registerClassToDefine(JarClassLoader.getInstance().loadClass(path));
                } catch (ClassNotFoundException e) {
                    new ModifyInternalException(e).printStackTrace(out);
                } catch (Throwable t) {
                    t.printStackTrace(out);
                }
            }

            for (String path : modify) {
                if (path == null || !parsedModifyClasses.add(path)) continue;
                try {
                    if (InternalBootManager.getInstance().isLogParser()) {
                        out.println("[Parser]: visted class: " + path);
                        out.println();
                    }
                    // the @Modify class is only read as bytecode: it is never loaded
                    ClassInfo modifyClass = parser.resolve(path.replace('.', '/'));
                    if (modifyClass == null) {
                        new ModifyFormatException("class bytecode not found: " + path).printStackTrace(out);
                        continue;
                    }
                    ModifyClass modifyClassRef = builder.build(modifyClass, this::hasTargetName);
                    if (modifyClassRef == null) continue;

                    modifyClasses.add(modifyClassRef);
                    if (InternalBootManager.getInstance().isLogParser()) dump(modifyClassRef, out);
                } catch (Throwable t) {
                    t.printStackTrace(out);
                }
            }
        }
    }

    private static void dump(ModifyClass modifyClassRef, PrintStream out) {
        for (ProvideField field : modifyClassRef.getProvideFields()) {
            out.println("[Parser]: serialize ProvideField: ");
            out.println("- name: " + field.field().name());
            out.println("- type: " + field.field().desc());
            out.println();
        }
        for (ProvideMethod method : modifyClassRef.getProvideMethods()) {
            out.println("[Parser]: serialize ProvideMethod: ");
            out.println("- name: " + method.method().name());
            out.println("- descriptor: " + method.method().desc());
            out.println();
        }
        for (ExtendField field : modifyClassRef.getExtendFields()) {
            out.println("[Parser]: serialize ExtendField: ");
            out.println("- name: " + field.fieldInfo().name());
            out.println("- type: " + field.fieldInfo().desc());
            out.println();
        }
        for (ExtendMethod method : modifyClassRef.getExtendMethods()) {
            out.println("[Parser]: serialize ExtendMethod: ");
            out.println("- name: " + method.methodInfo().name());
            out.println("- descriptor: " + method.methodInfo().desc());
            out.println();
        }
        for (ExtendConstructor constructor : modifyClassRef.getExtendConstructors()) {
            out.println("[Parser]: serialize ExtendConstructor: ");
            out.println("- constructor: " + constructor.constructorInfo());
            out.println();
        }
        for (InterfaceImplementation implementation : modifyClassRef.getImplementations()) {
            out.println("[Parser]: serialize Implementation: ");
            out.println("- interface: " + implementation.getClass().getName());
            out.println();
        }
        for (Injector injector : modifyClassRef.getInjectors()) {
            InjectData data = injector.injectData();
            out.println("[Parser]: serialize Injector: ");
            out.println("- method: " + (data == null ? "<null>" : data.method()));
            out.println("- descriptor: " + (data == null ? "<null>" : data.descriptor()));
            out.println("- point: " + (data == null ? "<null>" : data.at()));
            out.println("- index: " + (data == null ? "<null>" : data.index()));
            out.println("- priority: " + injector.getPriority());
            out.println();
        }
    }
}
