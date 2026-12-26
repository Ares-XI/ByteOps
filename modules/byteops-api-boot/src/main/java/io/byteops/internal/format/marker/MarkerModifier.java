package io.byteops.internal.format.marker;

import io.byteops.internal.InternalBootManager;
import io.byteops.internal.exceptions.ModifyFormatException;
import io.byteops.internal.exceptions.ModifyInternalException;
import io.byteops.internal.format.FunctionalModifier;
import org.jetbrains.annotations.ApiStatus;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.PrintStream;
import java.util.ArrayList;

/**
 * Applies access flag overlays to the target class and to the members that already exist in it.
 *
 * <p>Markers of {@code @Extend} members are applied by {@code ExtendField} and {@code ExtendMethod}
 * themselves, because those members are created by them. This modifier covers the class itself and
 * the members referenced by {@code @Provide}.
 */
@ApiStatus.Internal
public final class MarkerModifier implements FunctionalModifier {
    public static final MarkerModifier EMPTY = new MarkerModifier(new ArrayList<MarkerTarget>());

    private final MarkerTarget[] targets;

    public MarkerModifier(Iterable<MarkerTarget> targets) {
        ArrayList<MarkerTarget> copy = new ArrayList<>();
        if (targets != null) for (MarkerTarget target : targets) if (target != null) copy.add(target);
        this.targets = copy.toArray(new MarkerTarget[0]);
    }

    public boolean isEmpty() {
        return targets.length == 0;
    }

    public MarkerTarget[] targets() {
        return targets.clone();
    }

    @Override
    public byte[] modify(byte[] classBytes) {
        if (classBytes == null || classBytes.length == 0) return classBytes;
        if (isEmpty()) return classBytes;

        try {
            ClassReader reader = new ClassReader(classBytes);
            ClassNode classNode = new ClassNode();
            reader.accept(classNode, 0);

            for (MarkerTarget target : targets) apply(classNode, target);

            ClassWriter writer = new ClassWriter(reader, 0);
            classNode.accept(writer);
            return writer.toByteArray();
        } catch (ModifyFormatException e) {
            log(e);
            throw e;
        } catch (Throwable t) {
            log(t);
            throw new ModifyInternalException(t, "failed to apply " + targets.length + " marker target(s)");
        }
    }

    private void apply(ClassNode classNode, MarkerTarget target) {
        switch (target.kind()) {
            case CLASS: {
                classNode.access = target.flags().apply(classNode.access);
                MarkerResolver.validateAccess(MemberKind.CLASS, classNode.access, classNode.name);
                return;
            }
            case FIELD: {
                FieldNode field = findField(classNode, target);
                field.access = target.flags().apply(field.access);
                if ((target.flags().remove() & Opcodes.ACC_FINAL) != 0 && (field.access & Opcodes.ACC_STATIC) != 0) field.value = null;
                MarkerResolver.validateAccess(MemberKind.FIELD, field.access, classNode.name + "." + field.name);
                return;
            }
            case METHOD: {
                MethodNode method = findMethod(classNode, target);
                method.access = target.flags().apply(method.access);
                MarkerResolver.validateAccess(MemberKind.METHOD, method.access, classNode.name + "." + method.name + method.desc);
                return;
            }
            default:
                throw new ModifyFormatException("unsupported marker target: " + target.describe());
        }
    }

    private FieldNode findField(ClassNode classNode, MarkerTarget target) {
        for (FieldNode field : classNode.fields) {
            if (!field.name.equals(target.name())) continue;
            if (target.desc() != null && !field.desc.equals(target.desc())) continue;
            return field;
        }
        throw new ModifyFormatException("marker target field not found: " + target.describe());
    }

    private MethodNode findMethod(ClassNode classNode, MarkerTarget target) {
        for (MethodNode method : classNode.methods) {
            if (!method.name.equals(target.name())) continue;
            if (!method.desc.equals(target.desc())) continue;
            return method;
        }
        throw new ModifyFormatException("marker target method not found: " + target.describe());
    }

    private void log(Throwable throwable) {
        PrintStream stream = InternalBootManager.getInstance().getPrintStream();
        if (stream == null) stream = System.out;
        stream.println("[ByteOps][MarkerModifier] failed to apply markers");
        if (throwable != null) throwable.printStackTrace(stream);
    }
}
