### Что такое byteops-stubs-generator?

byteops-stubs-generator - это gradle plugin с специальной задачей generateStubs.
Таск generateStubs это независимая задача которая будет запускаться с помощью Intellij Run Configuratoin либо через терминал.


В чём суть задачи. Мой проект впринципе является runtime трансформером, это означает что на уровне исходников изменения не видны. 
Это не всегда удобно, т.к. нужно использовать такие операции которые переносят ошибки в рантайм(по типу кастов).
Я хочу решить эту проблему с помощью gradle плагина, который я уже создал.


Что будет происходить:
- После того как пользователь объявил все зависимости, описал свои modify структуры и конфиг, 
ему нужно обновить зависимости. Чтобы проще было пользоваться его модификациями.
- Пользователь вызывает задачу generateStubs через run configuration или через terminal.
- Исходники обновляются и пользователь легко пользуется своими изменениями.

Пример на основе VectorModify из GammaX-test-modify.

Раньше необходимо было два класса:
```java
public interface VectorAccessor {
    String getName_903e8i2193u20193u02918();
    double getMyCustomValue_903e8i2193u20193u02918();
    void setMyCustomValue_903e8i2193u20193u02918(double newMyCustomValue);
    void myInvoke_d21bh789d2h198pdhj189dh12890d();
}
```

```java
@Modify(Vector.class)
public abstract class VectorModify implements VectorAccessor {
    @Provide @Visible protected double x;
    @Provide @Visible protected double y;
    @Provide @Visible protected double z;

    @Provide private static final double epsilon = 0;
    @Provide private static Random random = new Random();

    @Extend private final String name_903e8i2193u20193u02918;
    @Extend public double myCustomValue_903e8i2193u20193u02918;

    @Provide
    public Vector add(@NotNull Vector vec) {
        return null;
    }

    @Extend
    @Override
    public String getName_903e8i2193u20193u02918() {
        return name_903e8i2193u20193u02918;
    }

    @Extend
    @Override
    public double getMyCustomValue_903e8i2193u20193u02918() {
        return myCustomValue_903e8i2193u20193u02918;
    }

    @Extend
    @Override
    public void setMyCustomValue_903e8i2193u20193u02918(double newMyCustomValue) {
        myCustomValue_903e8i2193u20193u02918 = newMyCustomValue;
    }

    @Extend
    @Override
    public void myInvoke_d21bh789d2h198pdhj189dh12890d() {
        System.out.println("Current vector: ");
        System.out.println("x: " + x);
        System.out.println("y: " + y);
        System.out.println("z: " + z);

        Vector added = add(new Vector(epsilon, 123, random.nextDouble()));

        System.out.println("New vector: ");
        System.out.println("x: " + added.getX());
        System.out.println("y: " + added.getY());
        System.out.println("z: " + added.getZ());
    }

    @Constructor
    public VectorModify(String string) {
        System.out.println("inited Vector with string: " + string);
        this.name_903e8i2193u20193u02918 = string;
        this.x = 0;
        this.y = 0;
        this.z = 0;
    }
}
```

Конфиг модификаций:

```json
{
    "modify": [
        "ru.dark.gammaXTestModify.modifies.VectorModify"
    ]
}
```

```java
Vector test = new Vector();
if(test instanceof VectorAccessor accessor) {
    System.out.println("my custom value" + accessor.getMyCustomValue_903e8i2193u20193u02918());
    System.out.println("name value: " + accessor.getName_903e8i2193u20193u02918());
    System.out.println("set new my custom value: " + 123213);
    
    accessor.setMyCustomValue_903e8i2193u20193u02918(123213);
    
    System.out.println("new my custom value: " + accessor.getMyCustomValue_903e8i2193u20193u02918());
    
    accessor.myInvoke_d21bh789d2h198pdhj189dh12890d();
    
    System.out.println("after my invoke: " + test.getX() + " " + test.getY() + " " + test.getZ());
}
```

просто для того чтобы вызвать Extend методы и то через каст. А разблокированные поля не обработать без методов вообще, 
новые поля тоже без новых методов также с кастом, про новый конструктор я вообще молчу.

C byteops-stubs-generator:

```java
@Modify(Vector.class)
public abstract class VectorModify {
    @Provide @Visible protected double x;
    @Provide @Visible protected double y;
    @Provide @Visible protected double z;

    @Provide private static final double epsilon = 0;
    @Provide private static Random random = new Random();

    @Extend private final String name_903e8i2193u20193u02918;
    @Extend public double myCustomValue_903e8i2193u20193u02918;

    @Provide
    public Vector add(@NotNull Vector vec) {
        return null;
    }

    @Extend
    public String getName_903e8i2193u20193u02918() {
        return name_903e8i2193u20193u02918;
    }

    @Extend
    public double getMyCustomValue_903e8i2193u20193u02918() {
        return myCustomValue_903e8i2193u20193u02918;
    }

    @Extend
    public void setMyCustomValue_903e8i2193u20193u02918(double newMyCustomValue) {
        myCustomValue_903e8i2193u20193u02918 = newMyCustomValue;
    }

    @Extend
    public void myInvoke_d21bh789d2h198pdhj189dh12890d() {
        System.out.println("Current vector: ");
        System.out.println("x: " + x);
        System.out.println("y: " + y);
        System.out.println("z: " + z);

        Vector added = add(new Vector(epsilon, 123, random.nextDouble()));

        System.out.println("New vector: ");
        System.out.println("x: " + added.getX());
        System.out.println("y: " + added.getY());
        System.out.println("z: " + added.getZ());
    }

    @Constructor
    public VectorModify(String string) {
        System.out.println("inited Vector with string: " + string);
        this.name_903e8i2193u20193u02918 = string;
        this.x = 0;
        this.y = 0;
        this.z = 0;
    }
}
```

```json
{
    "modify": [
        "ru.dark.gammaXTestModify.modifies.VectorModify"
    ]
}
```

```bash
./gradlew generateStubs
```

```java
Vector test = new Vector("a");

System.out.println("x: " + test.x);
System.out.println("y: " + test.y);
System.out.println("z: " + test.z);
System.out.println("my custom value" + test.getMyCustomValue_903e8i2193u20193u02918());
System.out.println("name value: " + test.getName_903e8i2193u20193u02918());
System.out.println("set new my custom value: " + 123213);

test.setMyCustomValue_903e8i2193u20193u02918(123213);

System.out.println("new my custom value: " + test.getMyCustomValue_903e8i2193u20193u02918());

test.myInvoke_d21bh789d2h198pdhj189dh12890d();

System.out.println("after my invoke: " + test.x + " " + test.y + " " + test.z);
```

Удобно же! И это будет работать, потому что мы с тобой переписали парсер так, что он парсит класс не загружая его. А в рантайме всё внутри класса же будет поэтому ошибками кидаться не должен jvm.

Теперь про unlock. Он нужен для того чтобы для демонстрации показать, что класс разблокирован(public). Это нужно чтобы пользователь мог сам разблокировать класс
который не публичный не находясь с ним в пакете. 

Пример:

```java
package io.byteops.internal.format.functional.inject;

final class LocalSlots {
    private LocalSlots() {}

    static List<LocalVariableNode> userLocals(MethodNode target) {
        List<LocalVariableNode> unique = new ArrayList<>();
        if (target.localVariables == null || target.localVariables.isEmpty()) return unique;

        int argsEndSlot = (target.access & Opcodes.ACC_STATIC) == 0 ? 1 : 0;
        for (Type argumentType : Type.getArgumentTypes(target.desc)) argsEndSlot += argumentType.getSize();

        Map<Integer, Boolean> seen = new HashMap<>();
        for (LocalVariableNode local : target.localVariables) {
            if (local.index < argsEndSlot) continue;
            if (seen.put(local.index, Boolean.TRUE) == null) unique.add(local);
        }
        unique.sort(Comparator.comparingInt(left -> left.index));
        return unique;
    }

    static int[] slots(MethodNode target, int maxLocalIndex) {
        int[] slots = new int[Math.max(maxLocalIndex + 1, 0)];
        Arrays.fill(slots, -1);
        if (slots.length == 0) return slots;
        List<LocalVariableNode> locals = userLocals(target);
        for (int i = 0; i < locals.size() && i < slots.length; i++) slots[i] = locals.get(i).index;
        return slots;
    }

    static Map<AbstractInsnNode, Integer> positions(MethodNode target) {
        Map<AbstractInsnNode, Integer> positions = new IdentityHashMap<>();
        int index = 0;
        for (AbstractInsnNode insn = target.instructions.getFirst(); insn != null; insn = insn.getNext()) positions.put(insn, index++);
        return positions;
    }

    static boolean inScope(MethodNode target, int slot, String descriptor, AbstractInsnNode anchor, Map<AbstractInsnNode, Integer> positions) {
        if (target.localVariables == null) return false;
        Integer anchorPosition = positions.get(anchor);
        if (anchorPosition == null) return false;

        for (LocalVariableNode local : target.localVariables) {
            if (local.index != slot || !local.desc.equals(descriptor)) continue;
            Integer start = positions.get(local.start);
            Integer end = positions.get(local.end);
            if (start == null || end == null) continue;
            if (anchorPosition >= start && anchorPosition <= end) return true;
        }
        return false;
    }
}
```

Конфиг модификаций:
```json
{
  "unlock": [
    "io.byteops.internal.format.functional.inject.LocalSlots"
  ]
} 
```

```bash
./gradlew generateStubs
```

```java
public final class LocalSlots { //Только на уровне исходников, в рантайме доступен не будет.
    private LocalSlots() {}

    static List<LocalVariableNode> userLocals(MethodNode target) {
        List<LocalVariableNode> unique = new ArrayList<>();
        if (target.localVariables == null || target.localVariables.isEmpty()) return unique;

        int argsEndSlot = (target.access & Opcodes.ACC_STATIC) == 0 ? 1 : 0;
        for (Type argumentType : Type.getArgumentTypes(target.desc)) argsEndSlot += argumentType.getSize();

        Map<Integer, Boolean> seen = new HashMap<>();
        for (LocalVariableNode local : target.localVariables) {
            if (local.index < argsEndSlot) continue;
            if (seen.put(local.index, Boolean.TRUE) == null) unique.add(local);
        }
        unique.sort(Comparator.comparingInt(left -> left.index));
        return unique;
    }

    static int[] slots(MethodNode target, int maxLocalIndex) {
        int[] slots = new int[Math.max(maxLocalIndex + 1, 0)];
        Arrays.fill(slots, -1);
        if (slots.length == 0) return slots;
        List<LocalVariableNode> locals = userLocals(target);
        for (int i = 0; i < locals.size() && i < slots.length; i++) slots[i] = locals.get(i).index;
        return slots;
    }

    static Map<AbstractInsnNode, Integer> positions(MethodNode target) {
        Map<AbstractInsnNode, Integer> positions = new IdentityHashMap<>();
        int index = 0;
        for (AbstractInsnNode insn = target.instructions.getFirst(); insn != null; insn = insn.getNext()) positions.put(insn, index++);
        return positions;
    }

    static boolean inScope(MethodNode target, int slot, String descriptor, AbstractInsnNode anchor, Map<AbstractInsnNode, Integer> positions) {
        if (target.localVariables == null) return false;
        Integer anchorPosition = positions.get(anchor);
        if (anchorPosition == null) return false;

        for (LocalVariableNode local : target.localVariables) {
            if (local.index != slot || !local.desc.equals(descriptor)) continue;
            Integer start = positions.get(local.start);
            Integer end = positions.get(local.end);
            if (start == null || end == null) continue;
            if (anchorPosition >= start && anchorPosition <= end) return true;
        }
        return false;
    }
}
```

```java
package io.test;

@Visible
@Modify(LocalSlots.class)
public abstract class LocalSlotsModify {}
```

```bash
./gradlew generateStubs
```

Конфиг модификаций:

```json
{
  "modify": [
    "io.test.LocalSlotsModify"
  ],
  "unlock": [
    "io.byteops.internal.format.functional.inject.LocalSlots"
  ]
}
```

```java
public final class LocalSlots { //Теперь по настоящему, но строку из unlock не убирать, т.к. исходники такого не оценят. и при обновлении наругается что такого класса нет.
    private LocalSlots() {}

    static List<LocalVariableNode> userLocals(MethodNode target) {
        List<LocalVariableNode> unique = new ArrayList<>();
        if (target.localVariables == null || target.localVariables.isEmpty()) return unique;

        int argsEndSlot = (target.access & Opcodes.ACC_STATIC) == 0 ? 1 : 0;
        for (Type argumentType : Type.getArgumentTypes(target.desc)) argsEndSlot += argumentType.getSize();

        Map<Integer, Boolean> seen = new HashMap<>();
        for (LocalVariableNode local : target.localVariables) {
            if (local.index < argsEndSlot) continue;
            if (seen.put(local.index, Boolean.TRUE) == null) unique.add(local);
        }
        unique.sort(Comparator.comparingInt(left -> left.index));
        return unique;
    }

    static int[] slots(MethodNode target, int maxLocalIndex) {
        int[] slots = new int[Math.max(maxLocalIndex + 1, 0)];
        Arrays.fill(slots, -1);
        if (slots.length == 0) return slots;
        List<LocalVariableNode> locals = userLocals(target);
        for (int i = 0; i < locals.size() && i < slots.length; i++) slots[i] = locals.get(i).index;
        return slots;
    }

    static Map<AbstractInsnNode, Integer> positions(MethodNode target) {
        Map<AbstractInsnNode, Integer> positions = new IdentityHashMap<>();
        int index = 0;
        for (AbstractInsnNode insn = target.instructions.getFirst(); insn != null; insn = insn.getNext()) positions.put(insn, index++);
        return positions;
    }

    static boolean inScope(MethodNode target, int slot, String descriptor, AbstractInsnNode anchor, Map<AbstractInsnNode, Integer> positions) {
        if (target.localVariables == null) return false;
        Integer anchorPosition = positions.get(anchor);
        if (anchorPosition == null) return false;

        for (LocalVariableNode local : target.localVariables) {
            if (local.index != slot || !local.desc.equals(descriptor)) continue;
            Integer start = positions.get(local.start);
            Integer end = positions.get(local.end);
            if (start == null || end == null) continue;
            if (anchorPosition >= start && anchorPosition <= end) return true;
        }
        return false;
    }
}
```