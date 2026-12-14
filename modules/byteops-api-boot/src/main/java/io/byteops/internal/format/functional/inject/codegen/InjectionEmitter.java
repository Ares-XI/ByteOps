package io.byteops.internal.format.functional.inject.codegen;

import io.byteops.internal.InternalBootManager;
import io.byteops.internal.format.data.ArgumentParameter;
import io.byteops.internal.format.functional.inject.InjectionSnippet;
import io.byteops.internal.format.functional.inject.Injector;
import io.byteops.internal.format.data.LocalParameter;
import io.byteops.internal.util.DescriptorFormat;
import io.byteops.modify.Arg;
import io.byteops.modify.Local;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TryCatchBlockNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.tree.analysis.BasicValue;
import org.objectweb.asm.tree.analysis.Frame;

import java.io.PrintStream;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.objectweb.asm.Opcodes.*;

public final class InjectionEmitter {
    private static final String INJECT_RESULT = "io/byteops/modify/util/InjectResult";

    private final Injector injector;
    private final Method method;
    private final Class<?> targetClass;
    private final String injectorName;
    private final int baseSlot;

    public InjectionEmitter(Injector injector, String injectorName, int baseSlot) {
        this.injector = injector;
        this.method = injector.getMethod();
        this.targetClass = injector.getTargetClass();
        this.injectorName = injectorName;
        this.baseSlot = baseSlot;
    }

    public InjectionSnippet buildSimple(MethodNode targetMethod) {
        Type returnType = Type.getReturnType(targetMethod.desc);
        InsnList callCode = buildCallCode(targetMethod);

        int throwableSlot = baseSlot + 1;
        LabelNode tryStart = new LabelNode();
        LabelNode tryEnd = new LabelNode();
        LabelNode catchStart = new LabelNode();
        LabelNode continueLabel = new LabelNode();

        InsnList tryBlock = new InsnList();
        tryBlock.add(tryStart);
        tryBlock.add(callCode);
        tryBlock.add(new VarInsnNode(ASTORE, baseSlot));
        addLocalUpdateLogic(tryBlock, targetMethod);
        tryBlock.add(new VarInsnNode(ALOAD, baseSlot));
        tryBlock.add(new MethodInsnNode(INVOKEVIRTUAL, INJECT_RESULT, "isStop", "()Z", false));
        tryBlock.add(new JumpInsnNode(IFEQ, continueLabel));
        addReturnLogic(tryBlock, returnType);
        tryBlock.add(tryEnd);
        tryBlock.add(catchStart);
        tryBlock.add(buildCatchBlock(throwableSlot));
        tryBlock.add(continueLabel);

        targetMethod.maxLocals = Math.max(targetMethod.maxLocals, throwableSlot + 1);
        targetMethod.maxStack = Math.max(targetMethod.maxStack, 4);

        return new InjectionSnippet(tryBlock, new TryCatchBlockNode(tryStart, tryEnd, catchStart, "java/lang/Throwable"));
    }

    public InjectionSnippet buildStackPreserving(MethodNode targetMethod, AbstractInsnNode anchor, MethodFrameAnalyzer frames) {
        Frame<BasicValue> frame = frames.frame(anchor);
        if (frame == null) {
            log("no frame for injection point in " + targetMethod.name);
            return null;
        }

        int stackSize = frame.getStackSize();
        if (stackSize == 0) return buildSimple(targetMethod);

        List<SpilledValue> spilled = new ArrayList<>();
        int currentSlot = baseSlot + 2;
        for (int i = stackSize - 1; i >= 0; i--) {
            BasicValue value = frame.getStack(i);
            Type type = value == null ? null : value.getType();
            if (type == null) {
                log("cannot spill uninitialized stack value in " + targetMethod.name);
                return null;
            }
            spilled.add(new SpilledValue(currentSlot, type));
            currentSlot += type.getSize();
        }

        int throwableSlot = baseSlot + 1;
        LabelNode tryStart = new LabelNode();
        LabelNode tryEnd = new LabelNode();
        LabelNode catchStart = new LabelNode();
        LabelNode continueLabel = new LabelNode();

        InsnList callCode = buildCallCode(targetMethod);
        Type returnType = Type.getReturnType(targetMethod.desc);

        InsnList tryBlock = new InsnList();
        tryBlock.add(tryStart);
        for (SpilledValue value : spilled) {
            tryBlock.add(new VarInsnNode(getStoreOpcode(value.type), value.slot));
        }
        tryBlock.add(callCode);
        tryBlock.add(new VarInsnNode(ASTORE, baseSlot));
        addLocalUpdateLogic(tryBlock, targetMethod);
        tryBlock.add(new VarInsnNode(ALOAD, baseSlot));
        tryBlock.add(new MethodInsnNode(INVOKEVIRTUAL, INJECT_RESULT, "isStop", "()Z", false));
        tryBlock.add(new JumpInsnNode(IFEQ, continueLabel));
        addReturnLogic(tryBlock, returnType);
        tryBlock.add(tryEnd);
        tryBlock.add(catchStart);
        tryBlock.add(buildCatchBlock(throwableSlot));
        tryBlock.add(continueLabel);

        for (int i = spilled.size() - 1; i >= 0; i--) {
            SpilledValue value = spilled.get(i);
            tryBlock.add(new VarInsnNode(getLoadOpcode(value.type), value.slot));
        }

        targetMethod.maxLocals = Math.max(targetMethod.maxLocals, currentSlot);
        targetMethod.maxStack = Math.max(targetMethod.maxStack, 4);

        return new InjectionSnippet(tryBlock, new TryCatchBlockNode(tryStart, tryEnd, catchStart, "java/lang/Throwable"));
    }


    public InjectionSnippet buildReturn(MethodNode targetMethod) {
        Type returnType = Type.getReturnType(targetMethod.desc);
        boolean isVoid = returnType == Type.VOID_TYPE;
        InsnList callCode = buildCallCode(targetMethod);

        int throwableSlot = baseSlot + 1;
        int returnValueSlot = baseSlot + 2;
        LabelNode tryStart = new LabelNode();
        LabelNode tryEnd = new LabelNode();
        LabelNode catchStart = new LabelNode();
        LabelNode continueLabel = new LabelNode();

        InsnList tryBlock = new InsnList();
        tryBlock.add(tryStart);
        if (!isVoid) tryBlock.add(new VarInsnNode(getStoreOpcode(returnType), returnValueSlot));
        tryBlock.add(callCode);
        tryBlock.add(new VarInsnNode(ASTORE, baseSlot));
        addLocalUpdateLogic(tryBlock, targetMethod);
        tryBlock.add(new VarInsnNode(ALOAD, baseSlot));
        tryBlock.add(new MethodInsnNode(INVOKEVIRTUAL, INJECT_RESULT, "isStop", "()Z", false));
        tryBlock.add(new JumpInsnNode(IFEQ, continueLabel));
        addReturnLogic(tryBlock, returnType);
        tryBlock.add(tryEnd);
        tryBlock.add(catchStart);
        tryBlock.add(buildCatchBlock(throwableSlot));
        tryBlock.add(continueLabel);
        if (!isVoid) tryBlock.add(new VarInsnNode(getLoadOpcode(returnType), returnValueSlot));

        targetMethod.maxLocals = Math.max(targetMethod.maxLocals, returnValueSlot + 1);
        targetMethod.maxStack = Math.max(targetMethod.maxStack, 4);

        return new InjectionSnippet(tryBlock, new TryCatchBlockNode(tryStart, tryEnd, catchStart, "java/lang/Throwable"));
    }


    public InjectionSnippet buildThrow(MethodNode targetMethod) {
        Type returnType = Type.getReturnType(targetMethod.desc);
        InsnList callCode = buildCallCode(targetMethod);

        int throwableSlot = baseSlot + 1;
        int exceptionSlot = baseSlot + 2;
        LabelNode tryStart = new LabelNode();
        LabelNode tryEnd = new LabelNode();
        LabelNode catchStart = new LabelNode();
        LabelNode continueLabel = new LabelNode();
        LabelNode restoreLabel = new LabelNode();

        InsnList tryBlock = new InsnList();
        tryBlock.add(tryStart);
        tryBlock.add(new VarInsnNode(ASTORE, exceptionSlot));
        tryBlock.add(callCode);
        tryBlock.add(new VarInsnNode(ASTORE, baseSlot));
        addLocalUpdateLogic(tryBlock, targetMethod);
        tryBlock.add(new VarInsnNode(ALOAD, baseSlot));
        tryBlock.add(new MethodInsnNode(INVOKEVIRTUAL, INJECT_RESULT, "isStop", "()Z", false));
        tryBlock.add(new JumpInsnNode(IFEQ, restoreLabel));
        addReturnLogic(tryBlock, returnType);
        tryBlock.add(restoreLabel);
        tryBlock.add(new VarInsnNode(ALOAD, exceptionSlot));
        tryBlock.add(tryEnd);
        tryBlock.add(catchStart);
        tryBlock.add(buildCatchBlock(throwableSlot));
        tryBlock.add(continueLabel);

        targetMethod.maxLocals = Math.max(targetMethod.maxLocals, exceptionSlot + 1);
        targetMethod.maxStack = Math.max(targetMethod.maxStack, 4);

        return new InjectionSnippet(tryBlock, new TryCatchBlockNode(tryStart, tryEnd, catchStart, "java/lang/Throwable"));
    }


    private InsnList buildCatchBlock(int throwableSlot) {
        InsnList catchBlock = new InsnList();
        catchBlock.add(new VarInsnNode(ASTORE, throwableSlot));
        catchBlock.add(new TypeInsnNode(NEW, "java/lang/RuntimeException"));
        catchBlock.add(new InsnNode(DUP));
        catchBlock.add(new VarInsnNode(ALOAD, throwableSlot));
        catchBlock.add(new MethodInsnNode(INVOKESPECIAL, "java/lang/RuntimeException", "<init>", "(Ljava/lang/Throwable;)V", false));
        catchBlock.add(new InsnNode(ATHROW));
        return catchBlock;
    }

    private InsnList buildCallCode(MethodNode targetMethod) {
        InsnList callCode = new InsnList();
        boolean targetStatic = (targetMethod.access & ACC_STATIC) != 0;
        boolean injectorStatic = Modifier.isStatic(method.getModifiers()) || targetStatic;

        if (!targetStatic && !injectorStatic) callCode.add(new VarInsnNode(ALOAD, 0));

        int base = targetStatic ? 0 : 1;
        ArgumentParameter[] args = injector.getArgumentParameters();
        if (args != null) {
            for (ArgumentParameter ap : args) {
                int idx = ap.parameter().getAnnotation(Arg.class).value();
                int paramIndex = DescriptorFormat.getParamIndex(targetMethod, idx, base);
                callCode.add(new VarInsnNode(DescriptorFormat.getLoadOpcode(ap.parameter().getType()), paramIndex));
            }
        }

        LocalParameter[] locals = injector.getLocalParameters();
        if (locals != null) {
            for (LocalParameter lp : locals) {
                int localIndex = lp.parameter().getAnnotation(Local.class).value();
                int rawSlot = resolveLocalSlot(targetMethod, localIndex);
                if (rawSlot == -1) continue;
                callCode.add(new VarInsnNode(DescriptorFormat.getLoadOpcode(lp.parameter().getType()), rawSlot));
            }
        }

        callCode.add(new MethodInsnNode(
                injectorStatic ? INVOKESTATIC : INVOKEVIRTUAL,
                targetClass.getName().replace('.', '/'),
                injectorName,
                DescriptorFormat.getMethodDescriptor(method),
                false
        ));
        return callCode;
    }

    private int resolveLocalSlot(MethodNode targetMethod, int localIndex) {
        if (targetMethod.localVariables == null || targetMethod.localVariables.isEmpty()) {
            log("No LocalVariableTable in " + targetMethod.name + ". Compile with -g.");
            return -1;
        }

        boolean isStatic = (targetMethod.access & ACC_STATIC) != 0;
        Type[] argTypes = Type.getArgumentTypes(targetMethod.desc);
        int argsEndSlot = isStatic ? 0 : 1;
        for (Type argType : argTypes) argsEndSlot += argType.getSize();

        List<org.objectweb.asm.tree.LocalVariableNode> userLocals = new ArrayList<>();
        for (org.objectweb.asm.tree.LocalVariableNode lvn : targetMethod.localVariables) {
            if (lvn.index >= argsEndSlot) userLocals.add(lvn);
        }

        Set<Integer> seenSlots = new HashSet<>();
        List<org.objectweb.asm.tree.LocalVariableNode> uniqueLocals = new ArrayList<>();
        for (org.objectweb.asm.tree.LocalVariableNode lvn : userLocals) {
            if (seenSlots.add(lvn.index)) uniqueLocals.add(lvn);
        }
        uniqueLocals.sort(new Comparator<org.objectweb.asm.tree.LocalVariableNode>() {
            @Override
            public int compare(org.objectweb.asm.tree.LocalVariableNode left, org.objectweb.asm.tree.LocalVariableNode right) {
                return Integer.compare(left.index, right.index);
            }
        });

        if (localIndex < 0 || localIndex >= uniqueLocals.size()) {
            log("@Local(" + localIndex + ") out of bounds in " + targetMethod.name);
            return -1;
        }
        return uniqueLocals.get(localIndex).index;
    }


    private void addLocalUpdateLogic(InsnList tryBlock, MethodNode targetMethod) {
        LocalParameter[] locals = injector.getLocalParameters();
        if (locals == null) return;

        for (LocalParameter lp : locals) {
            int localIndex = lp.parameter().getAnnotation(Local.class).value();
            int rawSlot = resolveLocalSlot(targetMethod, localIndex);
            if (rawSlot == -1) continue;

            Type paramType = Type.getType(lp.parameter().getType());
            tryBlock.add(new VarInsnNode(ALOAD, baseSlot));
            tryBlock.add(new IntInsnNode(SIPUSH, localIndex));
            tryBlock.add(new MethodInsnNode(INVOKEVIRTUAL, INJECT_RESULT, "hasLocalUpdate", "(I)Z", false));
            LabelNode skipUpdate = new LabelNode();
            tryBlock.add(new JumpInsnNode(IFEQ, skipUpdate));
            tryBlock.add(new VarInsnNode(ALOAD, baseSlot));
            tryBlock.add(new IntInsnNode(SIPUSH, localIndex));
            tryBlock.add(new MethodInsnNode(INVOKEVIRTUAL, INJECT_RESULT, "getLocalValue", "(I)Ljava/lang/Object;", false));

            if (paramType.getSort() == Type.OBJECT || paramType.getSort() == Type.ARRAY) {
                tryBlock.add(new TypeInsnNode(CHECKCAST, paramType.getInternalName()));
                tryBlock.add(new VarInsnNode(ASTORE, rawSlot));
            } else {
                String wrapperType = getWrapperType(paramType);
                tryBlock.add(new TypeInsnNode(CHECKCAST, wrapperType));
                tryBlock.add(new MethodInsnNode(INVOKEVIRTUAL, wrapperType, getUnboxMethod(paramType), getUnboxDesc(paramType), false));
                tryBlock.add(new VarInsnNode(getStoreOpcode(paramType), rawSlot));
            }
            tryBlock.add(skipUpdate);
        }
    }

    private void addReturnLogic(InsnList tryBlock, Type returnType) {
        if (returnType == Type.VOID_TYPE) {
            tryBlock.add(new InsnNode(RETURN));
        } else if (returnType.getSort() == Type.OBJECT || returnType.getSort() == Type.ARRAY) {
            tryBlock.add(new VarInsnNode(ALOAD, baseSlot));
            tryBlock.add(new MethodInsnNode(INVOKEVIRTUAL, INJECT_RESULT, "getValue", "()Ljava/lang/Object;", false));
            tryBlock.add(new TypeInsnNode(CHECKCAST, returnType.getInternalName()));
            tryBlock.add(new InsnNode(ARETURN));
        } else {
            tryBlock.add(new VarInsnNode(ALOAD, baseSlot));
            tryBlock.add(new MethodInsnNode(INVOKEVIRTUAL, INJECT_RESULT, "getValue", "()Ljava/lang/Object;", false));
            String wrapperType = getWrapperType(returnType);
            tryBlock.add(new TypeInsnNode(CHECKCAST, wrapperType));
            tryBlock.add(new MethodInsnNode(INVOKEVIRTUAL, wrapperType, getUnboxMethod(returnType), getUnboxDesc(returnType), false));
            tryBlock.add(new InsnNode(DescriptorFormat.getReturnOpcode(returnType)));
        }
    }


    private int getStoreOpcode(Type type) {
        if (type.getSort() == Type.OBJECT || type.getSort() == Type.ARRAY) return ASTORE;
        if (type == Type.LONG_TYPE) return LSTORE;
        if (type == Type.DOUBLE_TYPE) return DSTORE;
        if (type == Type.FLOAT_TYPE) return FSTORE;
        return ISTORE;
    }

    private int getLoadOpcode(Type type) {
        if (type.getSort() == Type.OBJECT || type.getSort() == Type.ARRAY) return ALOAD;
        if (type == Type.LONG_TYPE) return LLOAD;
        if (type == Type.DOUBLE_TYPE) return DLOAD;
        if (type == Type.FLOAT_TYPE) return FLOAD;
        return ILOAD;
    }

    private String getWrapperType(Type type) {
        if (type == Type.BOOLEAN_TYPE) return "java/lang/Boolean";
        if (type == Type.BYTE_TYPE) return "java/lang/Byte";
        if (type == Type.CHAR_TYPE) return "java/lang/Character";
        if (type == Type.SHORT_TYPE) return "java/lang/Short";
        if (type == Type.INT_TYPE) return "java/lang/Integer";
        if (type == Type.LONG_TYPE) return "java/lang/Long";
        if (type == Type.FLOAT_TYPE) return "java/lang/Float";
        if (type == Type.DOUBLE_TYPE) return "java/lang/Double";
        throw new IllegalArgumentException("Unknown primitive type: " + type);
    }

    private String getUnboxMethod(Type type) {
        if (type == Type.BOOLEAN_TYPE) return "booleanValue";
        if (type == Type.BYTE_TYPE) return "byteValue";
        if (type == Type.CHAR_TYPE) return "charValue";
        if (type == Type.SHORT_TYPE) return "shortValue";
        if (type == Type.INT_TYPE) return "intValue";
        if (type == Type.LONG_TYPE) return "longValue";
        if (type == Type.FLOAT_TYPE) return "floatValue";
        if (type == Type.DOUBLE_TYPE) return "doubleValue";
        throw new IllegalArgumentException("Unknown primitive type: " + type);
    }

    private String getUnboxDesc(Type type) {
        if (type == Type.BOOLEAN_TYPE) return "()Z";
        if (type == Type.BYTE_TYPE) return "()B";
        if (type == Type.CHAR_TYPE) return "()C";
        if (type == Type.SHORT_TYPE) return "()S";
        if (type == Type.INT_TYPE) return "()I";
        if (type == Type.LONG_TYPE) return "()J";
        if (type == Type.FLOAT_TYPE) return "()F";
        if (type == Type.DOUBLE_TYPE) return "()D";
        throw new IllegalArgumentException("Unknown primitive type: " + type);
    }

    private void log(String message) {
        PrintStream stream = InternalBootManager.getInstance().getPrintStream();
        if (stream == null) stream = System.out;
        stream.println("[ByteOps][Inject] " + message);
    }

    private static final class SpilledValue {
        private final int slot;
        private final Type type;

        private SpilledValue(int slot, Type type) {
            this.slot = slot;
            this.type = type;
        }
    }
}
