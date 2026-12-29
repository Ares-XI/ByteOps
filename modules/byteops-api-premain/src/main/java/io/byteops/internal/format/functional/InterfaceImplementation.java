package io.byteops.internal.format.functional;

import io.byteops.internal.InternalBootManager;
import io.byteops.internal.asm.ClassInfo;
import io.byteops.internal.asm.MemberLookup;
import io.byteops.internal.asm.MethodInfo;
import io.byteops.internal.exceptions.ModifyFormatException;
import io.byteops.internal.exceptions.ModifyInternalException;
import io.byteops.internal.format.FunctionalModifier;
import io.byteops.internal.instrumentation.AsmClassParser;
import org.jetbrains.annotations.ApiStatus;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.PrintStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@ApiStatus.Internal
public final class InterfaceImplementation implements FunctionalModifier {
    private final ClassInfo targetClass;
    private final ClassInfo interfaceClass;

    public InterfaceImplementation(ClassInfo targetClass, ClassInfo interfaceClass) {
        this.targetClass = targetClass;
        this.interfaceClass = interfaceClass;
    }

    @Override
    public byte[] modify(byte[] classBytes) {
        if (classBytes == null || classBytes.length == 0) return classBytes;

        try {
            if (targetClass == null || interfaceClass == null || !interfaceClass.isInterface()) throw new ModifyFormatException("invalid interface implementation for " + (targetClass == null ? "<null>" : targetClass.binaryName()));
            if (!isAccessible(interfaceClass, targetClass)) throw new ModifyFormatException("interface is not accessible from target: " + interfaceClass.binaryName());

            ClassReader reader = new ClassReader(classBytes);
            ClassNode classNode = new ClassNode();
            reader.accept(classNode, 0);

            if (targetClass.isAnnotation()) throw new ModifyFormatException("target class is not a normal class: " + targetClass.binaryName());
            if (!targetClass.internalName().equals(classNode.name)) throw new ModifyFormatException("target class mismatch: expected " + targetClass.binaryName() + ", got " + classNode.name.replace('/', '.'));

            if ((classNode.access & Opcodes.ACC_MODULE) != 0) throw new ModifyFormatException("cannot add interface to module-info");
            if ((classNode.access & Opcodes.ACC_ANNOTATION) != 0) throw new ModifyFormatException("cannot add interface to annotation type");

            String interfaceName = interfaceClass.internalName();
            if (classNode.interfaces.contains(interfaceName)) return classBytes;

            if ((classNode.access & Opcodes.ACC_INTERFACE) == 0 && (classNode.access & Opcodes.ACC_ABSTRACT) == 0) {
                if (MemberLookup.implementsInterface(targetClass, interfaceName, resolver())) return classBytes;

                Map<String, MethodInfo> required = collectRequiredMethods(interfaceClass);
                List<String> errors = new ArrayList<>();

                for (MethodInfo method : required.values()) {
                    if (!isImplemented(classNode, method)) {
                        errors.add("Method " + method.name() + method.desc() + " from interface " + interfaceClass.binaryName() + " is not implemented as public instance method");
                    }
                }

                if (!errors.isEmpty()) throw new ModifyFormatException(String.join("; ", errors) + " (target " + targetClass.binaryName() + ")");
            }

            classNode.interfaces.add(interfaceName);

            ClassWriter writer = new ClassWriter(reader, 0);
            classNode.accept(writer);
            return writer.toByteArray();
        } catch (ModifyFormatException e) {
            log(e);
            throw e;
        } catch (Throwable t) {
            log(t);
            throw new ModifyInternalException(t, "failed to add interface " + (interfaceClass == null ? "<null>" : interfaceClass.binaryName()) + " to " + (targetClass == null ? "<null>" : targetClass.binaryName()));
        }
    }

    private void log(Throwable throwable) {
        PrintStream stream = out();
        stream.println("[ByteOps][InterfaceImplementation] failed to add " + (interfaceClass == null ? "<null>" : interfaceClass.binaryName()));
        if (throwable != null) throwable.printStackTrace(stream);
    }

    private Map<String, MethodInfo> collectRequiredMethods(ClassInfo iface) {
        Map<String, MethodInfo> result = new LinkedHashMap<>();
        collectRequiredMethods(iface, result, new HashSet<String>());
        return result;
    }

    private void collectRequiredMethods(ClassInfo iface, Map<String, MethodInfo> result, Set<String> visited) {
        if (iface == null || !visited.add(iface.internalName())) return;

        for (MethodInfo method : iface.methods()) {
            int access = method.access();
            if ((access & Opcodes.ACC_STATIC) != 0 || (access & Opcodes.ACC_PRIVATE) != 0) continue;
            if ((access & Opcodes.ACC_ABSTRACT) == 0) continue;
            if (isObjectMethod(method)) continue;

            String key = method.name() + method.desc();
            if (!result.containsKey(key)) result.put(key, method);
        }

        for (String parent : iface.interfaces()) collectRequiredMethods(resolver().resolve(parent), result, visited);
    }

    private boolean isImplemented(ClassNode classNode, MethodInfo interfaceMethod) {
        String name = interfaceMethod.name();
        String descriptor = interfaceMethod.desc();

        for (MethodNode method : classNode.methods) if (method.name.equals(name) && method.desc.equals(descriptor)) return isValidImplementation(method.access, classNode.access);

        MemberLookup.Resolver resolver = resolver();
        Set<String> visited = new HashSet<>();
        for (ClassInfo current = targetClass; current != null && visited.add(current.internalName()); ) {
            MethodInfo method = current.method(name, descriptor);
            if (method != null) return isValidImplementation(method.access(), classNode.access);
            current = current.superName() == null ? null : resolver.resolve(current.superName());
        }

        return false;
    }

    private boolean isValidImplementation(int methodAccess, int classAccess) {
        if ((methodAccess & Opcodes.ACC_PUBLIC) == 0) return false;
        if ((methodAccess & Opcodes.ACC_STATIC) != 0) return false;
        if ((methodAccess & Opcodes.ACC_PRIVATE) != 0) return false;
        return (methodAccess & Opcodes.ACC_ABSTRACT) == 0 || (classAccess & Opcodes.ACC_ABSTRACT) != 0;
    }

    private boolean isObjectMethod(MethodInfo method) {
        String name = method.name();
        String descriptor = method.desc();
        if (name.equals("equals") && descriptor.equals("(Ljava/lang/Object;)Z")) return true;
        if (name.equals("hashCode") && descriptor.equals("()I")) return true;
        return name.equals("toString") && descriptor.equals("()Ljava/lang/String;");
    }

    private boolean isAccessible(ClassInfo type, ClassInfo target) {
        if (type.isPublic()) return true;
        if ((type.access() & Opcodes.ACC_PRIVATE) != 0) return false;
        return type.packageName().equals(target.packageName());
    }

    private MemberLookup.Resolver resolver() {
        AsmClassParser parser = AsmClassParser.getInstance();
        return parser == null ? name -> null : parser.resolver();
    }

    private PrintStream out() {
        PrintStream stream = InternalBootManager.getInstance().getPrintStream();
        return stream == null ? System.out : stream;
    }
}
