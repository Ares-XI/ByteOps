package io.byteops.internal.format.functional;

import io.byteops.internal.InternalBootManager;
import io.byteops.internal.exceptions.ModifyFormatException;
import io.byteops.internal.exceptions.ModifyInternalException;
import io.byteops.internal.format.FunctionalModifier;
import io.byteops.internal.util.DescriptorFormat;
import org.jetbrains.annotations.ApiStatus;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.PrintStream;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@ApiStatus.Internal
public final class InterfaceImplementation implements FunctionalModifier {
    private final Class<?> targetClass;
    private final Class<?> interfaceClass;

    public InterfaceImplementation(Class<?> targetClass, Class<?> interfaceClass) {
        this.targetClass = targetClass;
        this.interfaceClass = interfaceClass;
    }

    @Override
    public byte[] modify(byte[] classBytes) {
        if (classBytes == null || classBytes.length == 0) return classBytes;

        try {
            if (targetClass == null || interfaceClass == null || !interfaceClass.isInterface()) throw new ModifyFormatException("invalid interface implementation for " + targetClass);
            if (!isAccessible(interfaceClass, targetClass)) throw new ModifyFormatException("interface is not accessible from target: " + interfaceClass.getName());

            ClassReader reader = new ClassReader(classBytes);
            ClassNode classNode = new ClassNode();
            reader.accept(classNode, 0);

            if (targetClass.isPrimitive() || targetClass.isArray() || targetClass.isAnnotation()) throw new ModifyFormatException("target class is not a normal class: " + targetClass.getName());
            if (!targetClass.getName().replace('.', '/').equals(classNode.name)) throw new ModifyFormatException("target class mismatch: expected " + targetClass.getName() + ", got " + classNode.name.replace('/', '.'));

            if ((classNode.access & Opcodes.ACC_MODULE) != 0) throw new ModifyFormatException("cannot add interface to module-info");
            if ((classNode.access & Opcodes.ACC_ANNOTATION) != 0) throw new ModifyFormatException("cannot add interface to annotation type");

            String interfaceName = internalName(interfaceClass);
            if (classNode.interfaces.contains(interfaceName)) return classBytes;

            if ((classNode.access & Opcodes.ACC_INTERFACE) == 0 && (classNode.access & Opcodes.ACC_ABSTRACT) == 0) {
                if (interfaceClass.isAssignableFrom(targetClass)) return classBytes;

                Map<String, Method> required = collectRequiredMethods(interfaceClass);
                List<String> errors = new ArrayList<>();

                for (Method method : required.values()) {
                    if (!isImplemented(classNode, method)) {
                        errors.add("Method " + method.getName() + DescriptorFormat.getMethodDescriptor(method) + " from interface " + interfaceClass.getName() + " is not implemented as public instance method");
                    }
                }

                if (!errors.isEmpty()) throw new ModifyFormatException(String.join("; ", errors) + " (target " + targetClass.getName() + ")");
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
            throw new ModifyInternalException(t, "failed to add interface " + (interfaceClass == null ? "<null>" : interfaceClass.getName()) + " to " + (targetClass == null ? "<null>" : targetClass.getName()));
        }
    }

    private void log(Throwable throwable) {
        PrintStream stream = out();
        stream.println("[ByteOps][InterfaceImplementation] failed to add " + (interfaceClass == null ? "<null>" : interfaceClass.getName()));
        if (throwable != null) throwable.printStackTrace(stream);
    }

    private Map<String, Method> collectRequiredMethods(Class<?> iface) {
        Map<String, Method> result = new LinkedHashMap<>();
        collectRequiredMethods(iface, result, new HashSet<>());
        return result;
    }

    private void collectRequiredMethods(Class<?> iface, Map<String, Method> result, Set<Class<?>> visited) {
        if (iface == null || !visited.add(iface)) return;

        for (Method method : iface.getDeclaredMethods()) {
            int modifiers = method.getModifiers();
            if (Modifier.isStatic(modifiers) || Modifier.isPrivate(modifiers)) continue;
            if (method.isDefault()) continue;
            if (!Modifier.isAbstract(modifiers)) continue;
            if (isObjectMethod(method)) continue;

            String key = method.getName() + DescriptorFormat.getMethodDescriptor(method);
            if (!result.containsKey(key)) result.put(key, method);
        }

        for (Class<?> parent : iface.getInterfaces()) collectRequiredMethods(parent, result, visited);
    }

    private boolean isImplemented(ClassNode classNode, Method interfaceMethod) {
        String name = interfaceMethod.getName();
        String descriptor = DescriptorFormat.getMethodDescriptor(interfaceMethod);

        for (MethodNode method : classNode.methods) if (method.name.equals(name) && method.desc.equals(descriptor)) return isValidImplementation(method.access, classNode.access);

        for (Class<?> current = targetClass; current != null; current = current.getSuperclass()) {
            for (Method method : current.getDeclaredMethods()) {
                if (!method.getName().equals(name)) continue;
                if (!DescriptorFormat.getMethodDescriptor(method).equals(descriptor)) continue;
                return isValidImplementation(method.getModifiers(), classNode.access);
            }
        }

        return false;
    }

    private boolean isValidImplementation(int methodAccess, int classAccess) {
        if ((methodAccess & Opcodes.ACC_PUBLIC) == 0) return false;
        if ((methodAccess & Opcodes.ACC_STATIC) != 0) return false;
        if ((methodAccess & Opcodes.ACC_PRIVATE) != 0) return false;
        return (methodAccess & Opcodes.ACC_ABSTRACT) == 0 || (classAccess & Opcodes.ACC_ABSTRACT) != 0;
    }

    private boolean isObjectMethod(Method method) {
        String name = method.getName();
        String descriptor = DescriptorFormat.getMethodDescriptor(method);
        if (name.equals("equals") && descriptor.equals("(Ljava/lang/Object;)Z")) return true;
        if (name.equals("hashCode") && descriptor.equals("()I")) return true;
        return name.equals("toString") && descriptor.equals("()Ljava/lang/String;");
    }

    private boolean isAccessible(Class<?> type, Class<?> target) {
        int modifiers = type.getModifiers();
        if (Modifier.isPublic(modifiers)) return true;
        if (Modifier.isPrivate(modifiers)) return false;
        return packageName(type).equals(packageName(target));
    }

    private String packageName(Class<?> type) {
        String name = type.getName();
        int index = name.lastIndexOf('.');
        return index < 0 ? "" : name.substring(0, index);
    }

    private String internalName(Class<?> type) {
        return type.getName().replace('.', '/');
    }

    private PrintStream out() {
        PrintStream stream = InternalBootManager.getInstance().getPrintStream();
        return stream == null ? System.out : stream;
    }
}