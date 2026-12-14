 package io.byteops.internal.util.visitor;

import org.jetbrains.annotations.ApiStatus;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

import io.byteops.internal.format.data.MemberMapping;

import java.lang.reflect.Method;
import java.util.*;

@ApiStatus.Internal
public final class InjectMethodVisitor extends MethodVisitor {
    private final String targetName;
    private final String modifyName;
    private final Map<String, MemberMapping> fieldMap;
    private final Map<String, MemberMapping> methodMap;

    public InsnList instructions;
    public final List<TryCatchBlockNode> tryCatchBlocks = new ArrayList<>();
    public final List<LocalVariableNode> localVariables = new ArrayList<>();
    public final List<LineNumberNode> lineNumbers = new ArrayList<>();
    public final InsnList insnList = new InsnList();

    private final Map<Label, LabelNode> labelMap = new HashMap<>();

    public int maxLocals;
    public int maxStack;

    public InjectMethodVisitor(Method method, Class<?> targetClass, Map<String, MemberMapping> fieldMap, Map<String, MemberMapping> methodMap) {
        super(Opcodes.ASM9);
        this.targetName = targetClass.getName().replace('.', '/');
        this.modifyName = method.getDeclaringClass().getName().replace('.', '/');
        this.fieldMap = fieldMap;
        this.methodMap = methodMap;
    }

    private LabelNode getLabelNode(Label label) {
        return labelMap.computeIfAbsent(label, LabelNode::new);
    }

    @Override
    public void visitInsn(int opcode) { insnList.add(new InsnNode(opcode)); }

    @Override
    public void visitIntInsn(int opcode, int operand) { insnList.add(new IntInsnNode(opcode, operand)); }

    @Override
    public void visitVarInsn(int opcode, int var) { insnList.add(new VarInsnNode(opcode, var)); }

    @Override
    public void visitTypeInsn(int opcode, String type) {
        insnList.add(new TypeInsnNode(opcode, remapTypeName(type)));
    }

    @Override
    public void visitFieldInsn(int opcode, String owner, String name, String desc) {
        String key = owner + ":" + name + ":" + desc;
        MemberMapping mapping = fieldMap.get(key);
        if (mapping != null) insnList.add(new FieldInsnNode(opcode, mapping.owner(), mapping.name(), remapDescriptor(desc)));
        else if (owner.equals(modifyName)) insnList.add(new FieldInsnNode(opcode, targetName, name, remapDescriptor(desc)));
        else insnList.add(new FieldInsnNode(opcode, owner, name, remapDescriptor(desc)));
    }

    @Override
    public void visitMethodInsn(int opcode, String owner, String name, String desc, boolean itf) {
        String key = owner + ":" + name + ":" + desc;
        MemberMapping mapping = methodMap.get(key);
        if (mapping != null) insnList.add(new MethodInsnNode(opcode, mapping.owner(), mapping.name(), remapDescriptor(desc), itf));
        else if (owner.equals(modifyName)) insnList.add(new MethodInsnNode(opcode, targetName, name, remapDescriptor(desc), itf));
        else insnList.add(new MethodInsnNode(opcode, owner, name, remapDescriptor(desc), itf));
    }

    @Override
    public void visitInvokeDynamicInsn(String name, String desc, Handle bsm, Object... bsmArgs) {
        Object[] args = new Object[bsmArgs.length];
        for (int i = 0; i < bsmArgs.length; i++) args[i] = remapConstant(bsmArgs[i]);
        insnList.add(new InvokeDynamicInsnNode(name, remapDescriptor(desc), remapHandle(bsm), args));
    }

    @Override
    public void visitJumpInsn(int opcode, Label label) {
        insnList.add(new JumpInsnNode(opcode, getLabelNode(label)));
    }

    @Override
    public void visitLabel(Label label) {
        insnList.add(getLabelNode(label));
    }

    @Override
    public void visitLdcInsn(Object value) {
        insnList.add(new LdcInsnNode(remapConstant(value)));
    }

    @Override
    public void visitIincInsn(int var, int increment) {
        insnList.add(new IincInsnNode(var, increment));
    }

    @Override
    public void visitTableSwitchInsn(int min, int max, Label dflt, Label... labels) {
        LabelNode dfltNode = getLabelNode(dflt);
        LabelNode[] labelNodes = new LabelNode[labels.length];
        for (int i = 0; i < labels.length; i++) labelNodes[i] = getLabelNode(labels[i]);
        insnList.add(new TableSwitchInsnNode(min, max, dfltNode, labelNodes));
    }

    @Override
    public void visitLookupSwitchInsn(Label dflt, int[] keys, Label[] labels) {
        LabelNode dfltNode = getLabelNode(dflt);
        LabelNode[] labelNodes = new LabelNode[labels.length];
        for (int i = 0; i < labels.length; i++) labelNodes[i] = getLabelNode(labels[i]);
        insnList.add(new LookupSwitchInsnNode(dfltNode, keys, labelNodes));
    }

    @Override
    public void visitMultiANewArrayInsn(String desc, int dims) {
        insnList.add(new MultiANewArrayInsnNode(remapDescriptor(desc), dims));
    }

    @Override
    public void visitTryCatchBlock(Label start, Label end, Label handler, String type) {
        if (type != null) type = remapTypeName(type);
        tryCatchBlocks.add(new TryCatchBlockNode(
                getLabelNode(start),
                getLabelNode(end),
                getLabelNode(handler),
                type
        ));
    }

    @Override
    public void visitLineNumber(int line, Label start) {
        lineNumbers.add(new LineNumberNode(line, getLabelNode(start)));
    }

    @Override
    public void visitLocalVariable(String name, String desc, String signature, Label start, Label end, int index) {
        localVariables.add(new LocalVariableNode(
                name, remapDescriptor(desc), remapSignature(signature),
                getLabelNode(start),
                getLabelNode(end),
                index
        ));
    }

    private String remapDescriptor(String descriptor) {
        if (descriptor == null || modifyName == null || targetName == null) return descriptor;
        return descriptor.replace("L" + modifyName + ";", "L" + targetName + ";");
    }

    private String remapSignature(String signature) {
        if (signature == null || modifyName == null || targetName == null) return signature;
        return signature.replace("L" + modifyName + ";", "L" + targetName + ";");
    }

    private String remapTypeName(String name) {
        if (name == null || modifyName == null || targetName == null) return name;
        return name.equals(modifyName) ? targetName : name;
    }

    private Handle remapHandle(Handle handle) {
        if (handle == null || modifyName == null || targetName == null || !handle.getOwner().equals(modifyName)) return handle;
        boolean fieldHandle = handle.getTag() == Opcodes.H_GETFIELD || handle.getTag() == Opcodes.H_GETSTATIC || handle.getTag() == Opcodes.H_PUTFIELD || handle.getTag() == Opcodes.H_PUTSTATIC;
        String key = handle.getOwner() + ":" + handle.getName() + ":" + handle.getDesc();
        MemberMapping mapping = fieldHandle ? fieldMap.get(key) : methodMap.get(key);
        String owner = mapping == null ? targetName : mapping.owner();
        String name = mapping == null ? handle.getName() : mapping.name();
        return new Handle(handle.getTag(), owner, name, remapDescriptor(handle.getDesc()), handle.isInterface());
    }

    private Object remapConstant(Object value) {
        if (value instanceof Type) {
            Type type = (Type) value;
            if (type.getSort() == Type.OBJECT && type.getInternalName().equals(modifyName)) return Type.getObjectType(targetName);
            if (type.getSort() == Type.ARRAY) return Type.getType(remapDescriptor(type.getDescriptor()));
            if (type.getSort() == Type.METHOD) return Type.getMethodType(remapDescriptor(type.getDescriptor()));
            return type;
        }
        if (value instanceof Handle) return remapHandle((Handle) value);
        if (value instanceof ConstantDynamic) {
            ConstantDynamic dynamic = (ConstantDynamic) value;
            Object[] args = new Object[dynamic.getBootstrapMethodArgumentCount()];
            for (int i = 0; i < args.length; i++) args[i] = remapConstant(dynamic.getBootstrapMethodArgument(i));
            return new ConstantDynamic(dynamic.getName(), remapDescriptor(dynamic.getDescriptor()), remapHandle(dynamic.getBootstrapMethod()), args);
        }
        if (value instanceof List) {
            List<?> source = (List<?>) value;
            List<Object> result = new ArrayList<>(source.size());
            for (Object item : source) result.add(remapConstant(item));
            return result;
        }
        return value;
    }

    @Override
    public void visitFrame(int type, int nLocal, Object[] local, int nStack, Object[] stack) {}

    @Override
    public void visitMaxs(int maxStack, int maxLocals) {
        this.maxStack = maxStack;
        this.maxLocals = maxLocals;
    }

    @Override
    public void visitEnd() {
        instructions = insnList;
    }
}