package io.byteops.premainapi;

import io.byteops.internal.exceptions.ModifyFormatException;
import io.byteops.internal.format.FunctionalModifier;
import io.byteops.internal.format.ModifyClass;
import io.byteops.internal.format.functional.inject.InjectionEngine;
import io.byteops.internal.format.functional.inject.Injector;
import io.byteops.internal.format.marker.MarkerModifier;
import org.objectweb.asm.ClassReader;

import java.util.ArrayList;
import java.util.List;

public final class AsmClassModify {
    public static byte[] modify(byte[] bytecode, ModifyClass modifications) {
        if (bytecode == null || bytecode.length == 0) return bytecode;
        if (modifications == null) return bytecode;
        if (modifications.getTarget() == null) throw new ModifyFormatException("target class is unavailable for " + modifications.getModifyClassName());

        String className;
        try {
            className = new ClassReader(bytecode).getClassName();
        } catch (Throwable t) {
            throw new ModifyFormatException("failed to read class bytecode: " + t);
        }
        if (!modifications.getTarget().internalName().equals(className)) {
            throw new ModifyFormatException("target class mismatch: expected " + modifications.getTarget().binaryName() + ", got " + className.replace('/', '.'));
        }

        byte[] candidate = bytecode;
        MarkerModifier markers = modifications.getMarkers();
        if (markers != null && !markers.isEmpty()) candidate = markers.modify(candidate);
        candidate = applyAll(candidate, modifications.getExtendFields());
        candidate = applyAll(candidate, modifications.getExtendMethods());
        candidate = applyAll(candidate, modifications.getExtendConstructors());
        candidate = applyAll(candidate, modifications.getImplementations());

        List<Injector> injectors = new ArrayList<>();
        Injector[] declared = modifications.getInjectors();
        if (declared != null) for (Injector injector : declared) if (injector != null) injectors.add(injector);
        if (injectors.isEmpty()) return candidate;
        return InjectionEngine.apply(candidate, injectors, null);
    }

    private static <T extends FunctionalModifier> byte[] applyAll(byte[] bytecode, T[] modifiers) {
        if (modifiers == null) return bytecode;
        byte[] candidate = bytecode;
        for (T modifier : modifiers) if (modifier != null) candidate = modifier.modify(candidate);
        return candidate;
    }

    private AsmClassModify() {}
}
