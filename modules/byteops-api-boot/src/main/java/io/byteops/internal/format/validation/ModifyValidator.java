package io.byteops.internal.format.validation;

import io.byteops.internal.asm.ClassInfo;
import io.byteops.internal.asm.FieldInfo;
import io.byteops.internal.asm.MemberLookup;
import io.byteops.internal.asm.MethodInfo;
import io.byteops.internal.exceptions.ModifyFormatException;
import io.byteops.internal.instrumentation.AsmClassParser;
import org.jetbrains.annotations.ApiStatus;
import org.objectweb.asm.Opcodes;

import java.lang.reflect.Modifier;

/**
 * Checks {@code @Provide}, {@code @Extend} and {@code @Constructor} declarations against the target class.
 * Both sides come from bytecode ({@link ClassInfo}), so validation never loads the modify class or the target;
 * the class hierarchy is walked through the {@link AsmClassParser} the same way reflection used to walk it.
 *
 * <p>{@code @Provide} repeats the target member as it is declared: markers ({@code @Visible}, {@code @Mutable})
 * relax the target afterwards, while the transform runs, so they never take part in the check. A body-less
 * declaration is compiled as {@code abstract}, so it does not match a concrete target member.
 */
@ApiStatus.Internal
public final class ModifyValidator {
    private static final int FIELD_MASK = Opcodes.ACC_PUBLIC | Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED
            | Opcodes.ACC_STATIC | Opcodes.ACC_FINAL | Opcodes.ACC_VOLATILE | Opcodes.ACC_TRANSIENT;
    private static final int METHOD_MASK = Opcodes.ACC_PUBLIC | Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED
            | Opcodes.ACC_STATIC | Opcodes.ACC_FINAL | Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE | Opcodes.ACC_SYNCHRONIZED;

    public static void validateProvideField(FieldInfo source, ClassInfo targetClass) {
        if (source == null || targetClass == null) throw new ModifyFormatException("invalid @Provide field");
        FieldInfo target = MemberLookup.findDeclaredField(targetClass, source.name());
        if (target == null) target = MemberLookup.findField(targetClass, source.name(), resolver());
        if (target == null) throw new ModifyFormatException("@Provide field not found in target: " + targetClass.binaryName() + "." + source.name());
        if (!target.desc().equals(source.desc())) throw new ModifyFormatException("@Provide field type mismatch: " + source.name());
        compareProvideModifiers("@Provide field", source.name(), source.access() & FIELD_MASK, target.access() & FIELD_MASK);
    }

    public static void validateProvideMethod(MethodInfo source, ClassInfo targetClass) {
        if (source == null || targetClass == null) throw new ModifyFormatException("invalid @Provide method");
        MethodInfo target = MemberLookup.findDeclaredMethodByParameters(targetClass, source.name(), source.desc());
        if (target == null) target = MemberLookup.findMethodByParameters(targetClass, source.name(), source.desc(), resolver());
        if (target == null) throw new ModifyFormatException("@Provide method not found in target: " + targetClass.binaryName() + "." + source.name());
        if (!target.returnDesc().equals(source.returnDesc())) throw new ModifyFormatException("@Provide method return type mismatch: " + source.name());
        compareProvideModifiers("@Provide method", source.name(), source.access() & METHOD_MASK, target.access() & METHOD_MASK);
    }

    private static void compareProvideModifiers(String kind, String name, int sourceModifiers, int targetModifiers) {
        if (sourceModifiers == targetModifiers) return;
        throw new ModifyFormatException(kind + " modifiers mismatch: " + name
                + " (declared " + Modifier.toString(sourceModifiers)
                + ", target " + Modifier.toString(targetModifiers) + ")");
    }

    public static void validateExtendMethod(MethodInfo source, ClassInfo targetClass) {
        if (source == null || targetClass == null) throw new ModifyFormatException("invalid @Extend method");
        if (source.name().equals("<init>") || source.name().equals("<clinit>")) throw new ModifyFormatException("@Extend cannot be applied to constructors");
        if (MemberLookup.findDeclaredMethodByParameters(targetClass, source.name(), source.desc()) != null)
            throw new ModifyFormatException("@Extend method already exists in target: " + source.name());
        if (source.isPublic() && MemberLookup.findMethodByParameters(targetClass, source.name(), source.desc(), resolver()) != null)
            throw new ModifyFormatException("@Extend public method already exists in target: " + source.name());
    }

    public static void validateExtendField(FieldInfo source, ClassInfo targetClass) {
        if (source == null || targetClass == null) throw new ModifyFormatException("invalid @Extend field");
        if (MemberLookup.findDeclaredField(targetClass, source.name()) != null)
            throw new ModifyFormatException("@Extend field already exists in target: " + targetClass.binaryName() + "." + source.name());
        if (source.isPublic() && MemberLookup.findField(targetClass, source.name(), resolver()) != null)
            throw new ModifyFormatException("@Extend public field already exists in target: " + targetClass.binaryName() + "." + source.name());
    }

    public static void validateExtendConstructor(ClassInfo modifyClass, MethodInfo source, ClassInfo targetClass) {
        if (source == null || targetClass == null || modifyClass == null) throw new ModifyFormatException("invalid @Constructor");
        if (targetClass.isInterface() || targetClass.isAnnotation() || targetClass.isEnum())
            throw new ModifyFormatException("@Constructor target must be a normal class: " + targetClass.binaryName());

        String sourceSuperName = binaryName(modifyClass.superName());
        String targetSuperName = binaryName(targetClass.superName());
        if (sourceSuperName == null || !sourceSuperName.equals(targetSuperName)) {
            throw new ModifyFormatException("@Constructor requires the modify class superclass (" + sourceSuperName + ") to match the target superclass (" + targetSuperName + "): " + modifyClass.binaryName());
        }

        if (MemberLookup.findDeclaredConstructor(targetClass, source.desc()) != null)
            throw new ModifyFormatException("constructor already exists in target: " + targetClass.binaryName() + ".<init>" + source.desc());
    }

    public static void validateMarkerConstructor(MethodInfo source, ClassInfo targetClass) {
        if (source == null || targetClass == null) throw new ModifyFormatException("invalid marker constructor");
        if (MemberLookup.findDeclaredConstructor(targetClass, source.desc()) == null)
            throw new ModifyFormatException("marker constructor not found in target: " + targetClass.binaryName() + ".<init>" + source.desc());
    }

    private static String binaryName(String internalName) {
        return internalName == null ? null : internalName.replace('/', '.');
    }

    private static MemberLookup.Resolver resolver() {
        AsmClassParser parser = AsmClassParser.getInstance();
        return parser == null ? name -> null : parser.resolver();
    }

    private ModifyValidator() {}
}
