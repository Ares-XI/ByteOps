# ByteOps Modify API

> **Note:** This module contains only annotations.
> The actual transformation logic is in `api-premain`.
> For compilation use Java Agent with `api-premain` implementation.

**api-modify** — annotation-based API for modifying Java classes at runtime.

### Info:
- [Repository](#repository)
- [Dependency](#dependency)
- [Config](#config)
- [Modify](#modify)
- [Provide](#provide)
- [Extend](#extend)
- [Constructor](#constructor)
- [Implementation](#implementation)
- [Inject](#inject)
    - [MethodReference](#method-reference)
    - [Injection Points](#injection-points-at)
    - [Argument](#argument)
    - [InjectResult](#inject-result)
    - [Local and LocalData](#local-and-localdata)
- [Complete Examples](#complete-examples)
- [Important Notes](#important-notices)
- [See Also](#see-also)

---

## Repository:

Maven:
```xml
<repositories>
    <repository>
        <id>jitpack.io</id>
        <url>https://jitpack.io</url>
    </repository>
</repositories>
```

Gradle(groovy):
```groovy
maven { 
    url 'https://jitpack.io' 
}
```

Gradle(kotlin script):
```kotlin
maven { 
    url = uri("https://jitpack.io") 
}
```

[**Back to info**](#info)

---

## Dependency:

Maven:
```xml
<dependency>
    <groupId>com.github.Ares-XI.ByteOps</groupId>
    <artifactId>byteops-api-modify</artifactId>
    <version>v1.0.0-beta.0.4</version>
    <scope>provided</scope>
</dependency>
```

Gradle(groovy):
```groovy
compileOnly 'com.github.Ares-XI.ByteOps:byteops-api-modify:v1.0.0-beta.0.4'
```

Gradle(kotlin script)
```kotlin
compileOnly("com.github.Ares-XI.ByteOps:byteops-api-modify:v1.0.0-beta.0.4")
```

[**Back to info**](#info)

---

## Config:

In `api-premain` config is start point. Config must contain [Json](https://en.wikipedia.org/wiki/JSON) format.
Config serialize class `io.byteops.internal.util.ModifyConfigFormat` which contains those fields:
- Array of [`@Modify`](#modify) classes. (Must be initialized)
- Array of classes, which will be added to classpath if they are not loaded automatically(reflection etc.)

Config must be located in resource folder, is named that way, as indicated in the Java Agent (which uses `api-premain`) and end with `.json`.
If you don't know the value of the config name parameter at startup, use the config name `$byteops.json`, api-premain will parse it automatically anyway.

**Example:**
```json
{
  "modify": [
    "com.example.modifications.FirstMod",
    "com.example.modifications.SecondMod"
  ],
  "classpath": [
    "com.example.utils.HelperClass"
  ]
}
```

[**Back to info**](#info)

---

## Modify:

[`@Modify`](src/main/java/io/byteops/modify/Modify.java) is a parent annotation which use, to get class which will be modified.
`@Modify` must be:
- annotated to ABSTRACT class(if you annotate it into a class or interface it will cause `ModifyFormatExepion` in runtime)
- contain class reference which will be modified.

**Bytecode parsing:** `@Modify` classes are read from their class files with ASM, never loaded: the parser
takes annotations, markers, members and the target metadata from bytes, so the static initializer of a modify
class does not run and the target class does not have to be on the class path while parsing. Validation
errors (`@Provide`/`@Extend`/`@Constructor`) are reported per member and only that member is skipped.

**Atomicity:** all changes of one `@Modify` class are applied as a unit. If an `@Extend` field,
an `@Extend` method or an interface implementation cannot be applied, every change of this class is
rolled back and its `@Inject` methods are not used, while `@Modify` classes of the same target that
were applied successfully are kept. Modifiers never fail silently: injections reference the members
they add, so a skipped change would turn into `NoSuchFieldError`/`NoSuchMethodError` at link time.

**Example class which will be modified:**
```java
public class Calculator {
    // ...
    // ...
    // ...
}
```

**Example modify class:**
```java
@Modify(Calculator.class)
public abstract class CalculatorMod {
    // ...
    // ...
    // ...
}
```

[**Back to info**](#info)

---

## Provide:

[`@Provide`](src/main/java/io/byteops/modify/Provide.java) allows you to get a field/method from the target class for work with that field/method.
Field modifiers in target class must equal modifiers in [`@Modify`](#modify) class with `@Provide`. Method signatures, and modifiers in target class should also equal in [`@Modify`](#modify) class with `@Provide`. The declaration repeats the target member as it is written, before markers: `@Visible` / `@Mutable` widen the target later, while the class is transformed.
A `@Provide` method declared without a body in an abstract modify class is compiled as `abstract`, and `abstract` is compared like any other modifier: `@Provide public Vector add(Vector vec) { return null; }` and `@Provide public abstract Vector add(Vector vec);` are **not** the same declaration. Give the declaration a body to match a concrete target method — the body is never copied into the target, `@Provide` only maps the member reference.

> **Note.** If the target member is not found, or its type/modifiers do not match, `ModifyFormatException` is printed while parsing and this `@Provide` member is skipped; the rest of the `@Modify` class is still applied.

**Example class which will be modified:**

```java
public class Calculator {
    private static UUID classUUID = UUID.randomUUID;
    
    private boolean isValid = CalculatorUtils.isValid();

    public int add(int a, int b) {
        return a + b;
    }

    public int subtract(int a, int b) {
        return a - b;
    }

    public int multiply(int a, int b) {
        return a * b;
    }

    public int divide(int a, int b) {
        if (b == 0) throw new ArithmeticException("divide to zero not allowed");
        return a / b;
    }
}
```

**Example modify class:**

```java
@Modify(Calculator.class)
public abstract class CalculatorMod {
    @Provide
    private static UUID classUUID;

    @Provide
    private boolean isValid;

    @Provide
    public int add(int a, int b) { 
        return 0; //fallback value doesn't matter will be used original method in target class
    }
}
```

[**Back to info**](#info)

---

## Extend:

[`@Extend`](src/main/java/io/byteops/modify/Extend.java) allows you to add a new field/method from the target class.
> **Note for `@Extend` fields and methods.** 
> All `@Extend` fields and `@Extend` methods will be added in RUNTIME, it means you won't be able to get/set the `@Extend` field or invoke the `@Extend` method.
> Use [`Implementation`](#implementation) to get/set methods and invoke methods. Or use reflection etc. 

> **Note for name conflicts.** An `@Extend` field whose name already exists in the target (a declared field, or a `public` field of a superclass) and an `@Extend` method with the same signature as a target method are rejected while parsing: `@Extend field already exists in target` / `@Extend method already exists in target` is printed and only that member is skipped, the rest of the `@Modify` class is still applied. Constructors are added with [`@Constructor`](#constructor).

> **Note for `@Extend` fields**. 
> Value of new field will NOT move into target(except for `static final` fields with primitives or `java.lang.String` type, because they contain constant value).
> To set value use [`@Inject`](#inject) into constructors or static init block.


**Example class which will be modified(before):**

```java
public class Calculator {
    private static UUID classUUID = UUID.randomUUID;
    
    private boolean isValid = CalculatorUtils.isValid();

    public int add(int a, int b) {
        return a + b;
    }

    public int subtract(int a, int b) {
        return a - b;
    }

    public int multiply(int a, int b) {
        return a * b;
    }

    public int divide(int a, int b) {
        if (b == 0) throw new ArithmeticException("Деление на ноль");
        return a / b;
    }
}
```

**Example modify class:**

```java
@Modify(Calculator.class)
public abstract class CalculatorMod {
    @Provide
    private static UUID classUUID;

    @Provide
    private boolean isValid;

    @Provide
    public int add(int a, int b) {
        return 0;
    }

    @Extend
    private int doubleOperationCount;

    @Extend
    public double addDouble(double a, double b) {
        if(!isValid) throw new RuntimeException("Calculator is not valid: " + classUUID.toString());
        doubleOperationCount = add(doubleOperationCount, 1);
        return a + b;
    }

    @Extend
    public double subtractDouble(double a, double b) {
        if(!isValid) throw new RuntimeException("Calculator is not valid: " + classUUID.toString());
        doubleOperationCount = add(doubleOperationCount, 1);
        return a - b;
    }

    @Extend
    public double multiplyDouble(double a, double b) {
        if(!isValid) throw new RuntimeException("Calculator is not valid: " + classUUID.toString());
        doubleOperationCount = add(doubleOperationCount, 1);
        return a * b;
    }

    @Extend
    public double divideDouble(double a, double b) {
        if(!isValid) throw new RuntimeException("Calculator is not valid: " + classUUID.toString());
        if (b == 0) throw new ArithmeticException("divide to zero not allowed");
        doubleOperationCount = add(doubleOperationCount, 1);
        return a / b;
    }
    
    @Extend
    public int getDoubleOperationCount() {
        return doubleOperationCount;
    }
}
```

**Example class which will be modified(after):**

```java
public class Calculator {
    private static UUID classUUID = UUID.randomUUID;
    
    private boolean isValid = CalculatorUtils.isValid();
    
    private int doubleOperationCount;

    public int add(int a, int b) {
        return a + b;
    }

    public int subtract(int a, int b) {
        return a - b;
    }

    public int multiply(int a, int b) {
        return a * b;
    }

    public int divide(int a, int b) {
        if (b == 0) throw new ArithmeticException("Деление на ноль");
        return a / b;
    }
    
    public double addDouble(double a, double b) {
        if(!isValid) throw new RuntimeException("Calculator is not valid: " + classUUID.toString());
        doubleOperationCount = add(doubleOperationCount, 1);
        return a + b;
    }
    
    public double subtractDouble(double a, double b) {
        if(!isValid) throw new RuntimeException("Calculator is not valid: " + classUUID.toString());
        doubleOperationCount = add(doubleOperationCount, 1);
        return a - b;
    }
    
    public double multiplyDouble(double a, double b) {
        if(!isValid) throw new RuntimeException("Calculator is not valid: " + classUUID.toString());
        doubleOperationCount = add(doubleOperationCount, 1);
        return a * b;
    }
    
    public double divideDouble(double a, double b) {
        if(!isValid) throw new RuntimeException("Calculator is not valid: " + classUUID.toString());
        if (b == 0) throw new ArithmeticException("divide to zero not allowed");
        doubleOperationCount = add(doubleOperationCount, 1);
        return a / b;
    }
    
    public int getDoubleOperationCount() {
        return doubleOperationCount;
    }
}
```

[**Back to info**](#info)

---

## Constructor:

[`@Constructor`](src/main/java/io/byteops/modify/Constructor.java) adds a constructor of the `@Modify` class to the target class. The body is copied with the same member remapping as an [`@Extend`](#extend) method (`@Provide` fields/methods, `@Extend` fields/methods and lambdas are remapped), and the access modifier of the source constructor is preserved.

**Rules:**

- the target class must not be an `interface`, `@interface` or `enum`;
- the superclass of the `@Modify` class must match the superclass of the target: the copied constructor keeps its `super(...)` call, and a constructor may only call the constructor of its direct superclass. Because of that `@Constructor` cannot be used when the modify class extends the target itself. Without `@Constructor` the superclasses do not have to match;
- the signature must not exist in the target: `constructor already exists in target` is printed while parsing and this constructor is skipped (a second `@Constructor` with the same signature is rejected with `duplicate @Constructor`);
- `this(...)` may only delegate to another `@Constructor` of the same modify class, otherwise the modification fails;
- markers (`@Visible`, `@Mutable`) cannot be applied to `@Constructor`: the visibility is taken from the constructor declaration;
- a constructor that cannot be applied fails the whole `@Modify` class (see [@Modify](#modify) atomicity).

**Example:**

```java
public class Calculator {
    private int memory;

    private Calculator() {
        this.memory = 0;
    }
}
```

```java
@Modify(Calculator.class)
public abstract class CalculatorMod {
    @Provide
    private int memory;

    @Constructor
    public CalculatorMod(int initial) {
        this.memory = initial;
    }
}
```

After the modification `Calculator` has an additional `public Calculator(int initial)` constructor and `Calculator()` stays private. A `private CalculatorMod(int initial)` would add a `private Calculator(int initial)`.

[**Back to info**](#info)

---

## Implementation:

All implementations in [`@Modify`](#modify) class will be moved into target class, if you override all methods in implementation.

**Example interface:**
```java
public interface DoubleCalculator {
    double addDouble(double d1, double d2);
    double subtractDouble(double d1, double d2);
    double multiplyDouble(double d1, double d2);
    double divideDouble(double d1, double d2);
    int getOperationCount();
}
```

**Example class which will be modified(before):**

```java
public class Calculator {
    private static UUID classUUID = UUID.randomUUID;
    
    private boolean isValid = CalculatorUtils.isValid();

    public int add(int a, int b) {
        return a + b;
    }

    public int subtract(int a, int b) {
        return a - b;
    }

    public int multiply(int a, int b) {
        return a * b;
    }

    public int divide(int a, int b) {
        if (b == 0) throw new ArithmeticException("Деление на ноль");
        return a / b;
    }
}
```

**Example modify class:**

```java
@Modify(Calculator.class)
public abstract class CalculatorMod implements DoubleCalculator {
    @Provide
    private static UUID classUUID;

    @Provide
    private boolean isValid;

    @Provide
    public int add(int a, int b) {
        return 0;
    }

    @Extend
    private int doubleOperationCount;

    @Extend
    @Override
    public double addDouble(double a, double b) {
        if(!isValid) throw new RuntimeException("Calculator is not valid: " + classUUID.toString());
        doubleOperationCount = add(doubleOperationCount, 1);
        return a + b;
    }

    @Extend
    @Override
    public double subtractDouble(double a, double b) {
        if(!isValid) throw new RuntimeException("Calculator is not valid: " + classUUID.toString());
        doubleOperationCount = add(doubleOperationCount, 1);
        return a - b;
    }

    @Extend
    @Override
    public double multiplyDouble(double a, double b) {
        if(!isValid) throw new RuntimeException("Calculator is not valid: " + classUUID.toString());
        doubleOperationCount = add(doubleOperationCount, 1);
        return a * b;
    }

    @Extend
    @Override
    public double divideDouble(double a, double b) {
        if(!isValid) throw new RuntimeException("Calculator is not valid: " + classUUID.toString());
        if (b == 0) throw new ArithmeticException("divide to zero not allowed");
        doubleOperationCount = add(doubleOperationCount, 1);
        return a / b;
    }
    
    @Extend
    @Override
    public int getDoubleOperationCount() {
        return doubleOperationCount;
    }
}
```

**Example class which will be modified(after):**

```java
public class Calculator implements DoubleCalculator {
    private static UUID classUUID = UUID.randomUUID;
    
    private boolean isValid = CalculatorUtils.isValid();
    
    private int doubleOperationCount;

    public int add(int a, int b) {
        return a + b;
    }

    public int subtract(int a, int b) {
        return a - b;
    }

    public int multiply(int a, int b) {
        return a * b;
    }

    public int divide(int a, int b) {
        if (b == 0) throw new ArithmeticException("Деление на ноль");
        return a / b;
    }
    
    @Override
    public double addDouble(double a, double b) {
        if(!isValid) throw new RuntimeException("Calculator is not valid: " + classUUID.toString());
        doubleOperationCount = add(doubleOperationCount, 1);
        return a + b;
    }

    @Override
    public double subtractDouble(double a, double b) {
        if(!isValid) throw new RuntimeException("Calculator is not valid: " + classUUID.toString());
        doubleOperationCount = add(doubleOperationCount, 1);
        return a - b;
    }

    @Override
    public double multiplyDouble(double a, double b) {
        if(!isValid) throw new RuntimeException("Calculator is not valid: " + classUUID.toString());
        doubleOperationCount = add(doubleOperationCount, 1);
        return a * b;
    }

    @Override
    public double divideDouble(double a, double b) {
        if(!isValid) throw new RuntimeException("Calculator is not valid: " + classUUID.toString());
        if (b == 0) throw new ArithmeticException("divide to zero not allowed");
        doubleOperationCount = add(doubleOperationCount, 1);
        return a / b;
    }

    @Override
    public int getDoubleOperationCount() {
        return doubleOperationCount;
    }
}
```

**Usage:**
```java
Calculator calculator = new Calculator();
DoubleCalculator doubleCalc = (DoubleCalculator) calculator; //you can do invoke inlined

double result = doubleCalc.addDouble(5.5, 3.2);
int count = doubleCalc.getDoubleOperationCount();

System.out.println("Result: " + result);
System.out.println("Operations performed: " + count);
```

**Output:**
```
Result: 8.7
Operations performed: 1
```


[**Back to info**](#info)

---

## Markers:

Markers relax the access of the target class and of its members. They are ordinary runtime annotations in `io.byteops.modify`:

| Annotation | Effect |
|---|---|
| [`@Mutable`](src/main/java/io/byteops/modify/Mutable.java) | removes `final` (`ACC_FINAL`) |
| [`@Visible`](src/main/java/io/byteops/modify/Visible.java) | makes the element `public`: adds `ACC_PUBLIC`, clears `ACC_PRIVATE` / `ACC_PROTECTED` |

**Where a marker can be placed:**

| Place | Effect |
|---|---|
| modify class itself | access of the target **class** |
| `@Extend` field / method | access of the member that is added to the target |
| `@Provide` field | access of the existing target field, found by name |
| `@Provide` method | access of the existing target method, found by name and descriptor |
| constructor of the modify class | access of the existing target constructor, found by the parameter list (`@Visible` only) |

**Rules:**

- Markers only relax access, so a marker on an element that already is in the requested state is a no-op.
- For `@Provide` the target is compared with the source **before** the marker is applied, so the declaration repeats the current state of the target and the marker widens it afterwards: `@Provide @Visible private int value` matches a `private int value` target and then makes it `public`, `@Provide @Mutable private final int value` matches a `private final int value` target and then removes `final`.
- Markers on `@Inject` methods and on members without `@Provide`/`@Extend` are rejected.
- `@Visible` on a constructor of the modify class makes the target constructor with the same parameter list `public`. If the target has no such constructor, `ModifyFormatException` is printed while parsing and the marker is skipped, like a missing `@Provide` member. `@Mutable` cannot be applied to a constructor.
- Removing `final` from a `static` field drops its `ConstantValue`.
- Marker annotations are never copied into the target class.
- A marker that cannot be applied fails its whole modify class: all changes of the class are rolled back (see [@Modify](#modify) atomicity).

**Examples:**

```java
// target: private static final Material[] $VALUES, private final void extractMethodInstructions()

@Provide @Visible private static final Material[] $VALUES;             // $VALUES becomes public
@Provide @Visible private final void extractMethodInstructions() {}    // method becomes public
@Provide @Mutable private static final Material[] $VALUES;             // $VALUES loses final
@Provide @Mutable private final void extractMethodInstructions() {}    // method loses final

@Visible
@Modify(Test1.class)
public abstract class Test1Modify {
    @Visible
    Test1Modify(int value) {
    }
}                                                           // Test1 becomes public and Test1(int) becomes public

@Mutable
@Modify(Test1.class)
public abstract class Test1Modify {
}                                                           // Test1 loses final
```

**Notes:**

- `@Visible` on a nested class also applies to the `InnerClasses` entry of that class: the JVM takes the access flags of a nested class from there, so without it the class stays non-public at runtime. The entry in the outer class is not touched.
- Source-level visibility does not change: the compiler still resolves the target the same way, only the runtime access flags differ.

[**Back to info**](#info)

---

## Inject:

[`@Inject`](src/main/java/io/byteops/modify/Inject.java) is an annotation which help you add code into ready methods. 
`@Inject` must be annotated to method which returns [`InjectResult`](#inject-result). 
If target method `static`, `@Inject` method must be `static`. 

`@Inject` parameters:
- [MethodReference](#method-reference)(`@MethodReference`) (doesn't have a default value(required parameter))
- [Inject point](#inject-point)(`At`) (doesn't have a default value(required parameter))
- Index(`int`) (default value: 0)
- Priority(`int`) (default value: 0)

### Method Reference:
[`@MethodReference`](src/main/java/io/byteops/modify/util/MethodReference.java) is a data annotation which used in [`@Inject`](#inject) to set a details in which method do inject.

`@MethodReference` parameters:
- Method name(`String`)
- Parameter types(`Class<?>[]`) default value: empty array
- Result type(`Class<?>[]`) default: `void.class`

>**Note.**
> Constructors(and static init block) in bytecode looks like method with parameters with void result. 
> To inject code into constructor use method name `<init>`(or `<clinit>` if static init block)

### Inject Point:

[`At`](src/main/java/io/byteops/modify/util/At.java) is an enum class with points. List of inject point below:

### Injection Points (`At`)

| Injection Point | In Java Code                                                                        | In JVM Instructions                                             | Is `index` Support |
|-----------------|-------------------------------------------------------------------------------------|-----------------------------------------------------------------|--------------------|
| `HEAD`          | before the very beginning of the code (in constructors, after `super`/`this`)       | First safe instruction                                          | No                 |
| `RETURN`        | before `return`                                                                     | `RETURN`, `ARETURN`, `IRETURN`, `LRETURN`, `FRETURN`, `DRETURN` | Yes                |
| `INVOKE`        | before method/constructor/lambda calls                                              | `INVOKEVIRTUAL`, `INVOKESTATIC`, `INVOKESPECIAL`, `INVOKEINTERFACE`, `INVOKEDYNAMIC` | Yes |
| `BINARY`        | before arithmetic, bitwise, comparison, conversion and cast operations              | see list below                                                  | Yes                |
| `JUMP`          | before conditional/unconditional jumps and synchronized monitor operations         | see list below                                                  | Yes                |
| `NEW`           | before `new`, creating arrays                                                       | `NEW`, `NEWARRAY`, `ANEWARRAY`, `MULTIANEWARRAY`                | Yes                |
| `GET`           | before reads: locals, fields, arrays, constants                                     | see list below                                                  | Yes                |
| `PUT`           | before writes: locals, fields, arrays                                               | see list below                                                  | Yes                |
| `THROW`         | before `throw`                                                                      | `ATHROW`                                                        | Yes                |

`priority` is evaluated per injection point: a higher value is executed first. All injectors
are prepared against the same pre-injection method snapshot, so the number of injectors does
not change the selected instruction positions.


Get instructions:
```
GETFIELD
GETSTATIC
ILOAD
LLOAD
FLOAD
DLOAD
ALOAD
ARRAYLENGTH
IALOAD
LALOAD
FALOAD
DALOAD
AALOAD
BALOAD
CALOAD
SALOAD
LDC
BIPUSH
SIPUSH
ICONST_M1
ICONST_0
ICONST_1
ICONST_2
ICONST_3
ICONST_4
ICONST_5
LCONST_0
LCONST_1
FCONST_0
FCONST_1
FCONST_2
DCONST_0
DCONST_1
ACONST_NULL
```
Put instructions:
```
PUTFIELD
PUTSTATIC
ISTORE
LSTORE
FSTORE
DSTORE
ASTORE
IASTORE
LASTORE
FASTORE
DASTORE
AASTORE
BASTORE
CASTORE
SASTORE
```
Invoke instructions:
```
INVOKEVIRTUAL
INVOKESTATIC
INVOKESPECIAL
INVOKEINTERFACE
INVOKEDYNAMIC
```

Binary instructions:
```
IADD ISUB IMUL IDIV IREM INEG
LADD LSUB LMUL LDIV LREM LNEG
FADD FSUB FMUL FDIV FREM FNEG
DADD DSUB DMUL DDIV DREM DNEG
ISHL ISHR IUSHR LSHL LSHR LUSHR
IAND IOR IXOR LAND LOR LXOR
LCMP FCMPL FCMPG DCMPL DCMPG
I2L I2F I2D I2B I2C I2S
L2I L2F L2D F2I F2L F2D D2I D2L D2F
CHECKCAST INSTANCEOF
```

Jump instructions:
```
IFEQ IFNE IFLT IFGE IFGT IFLE
IF_ICMPEQ IF_ICMPNE IF_ICMPLT
IF_ICMPGE IF_ICMPGT IF_ICMPLE
IF_ACMPEQ IF_ACMPNE IFNULL IFNONNULL
GOTO JSR TABLESWITCH LOOKUPSWITCH
MONITORENTER MONITOREXIT
```

> **Note.**
> ByteOps uses ASM `Analyzer` to preserve the operand stack around an injection. If the selected
> instruction has a non-empty stack, the stack values are saved to temporary local slots, the
> injector is executed with an empty stack, and the values are restored before the original
> instruction. This keeps the original instruction position and avoids most `VerifyError`s.

### Argument:

[`@Arg`](src/main/java/io/byteops/modify/Arg.java) is an annotation which help to get argument from injected method. 
Value of annotation is an index from target method parameters index. 0 -> first parameter from target method.
Type from target method parameter and inject method parameter must equal.

> **Note.** Every `@Inject` parameter must be annotated with exactly one of `@Arg` or `@Local`.
> An unannotated parameter (or a parameter annotated with both) makes the injector ignored with a
> log message. Values are passed in declaration order, which is the injector method descriptor order.

### Inject Result:

[`InjectResult`](src/main/java/io/byteops/modify/util/InjectResult.java) is a data class which help to return custom result, or throw `RuntimeException`. 
`InjectResult` contain Generic type that will be returned.
`InjectResult` has three factory methods to init:

| Method                            | Description                                        | Return Type |
|-----------------------------------|----------------------------------------------------|-------------|
| `InjectResult.pass()`             | Continue normal execution                          | `Void`      |
| `InjectResult.stop()`             | Stop execution without returning a value           | `Void`      |
| `InjectResult.stop(T value)`      | Stop execution and return `value`                  | `T`         |
| `InjectResult.error(Throwable t)` | Stop execution and throw `t` as `RuntimeException` | `Void`      |

### Local and LocalData:

[`@Local`](src/main/java/io/byteops/modify/Local.java) is an annotation which helps to get a local variable from injected method.
Value of annotation is an index from target method local variable index. 0 -> first local variable from target method.
Type from target method local variable and inject method local variable must equal.

`@Local` requires debug information (`LocalVariableTable`, i.e. javac `-g`) and the local must be
assigned before the injection point. Otherwise the injector is ignored with a log message instead
of producing a `VerifyError` at class load time.

> **Warning.**
> If you try to get Local variable in injector, which called before that they're creating, code cause `VerifyError`.

[`LocalData`](src/main/java/io/byteops/modify/util/LocalData.java) is a data class which help you set data to local variables in target method.
Constructor:
- index(int) must equal to @Local index.
- value(Object) this is value which will be set to local variable. Type must be equal local variable in target method.

To set local variable use method in [InjectResult](#inject-result):
```java
withLocals(LocalData... locals);
```

### Examples:

If you don't understand how to use injectors, you can watch examples:

[`Examples`](../../examples/InjectExample.md)

[**Back to info**](#info)

---

## Complete examples:

To see complete examples you can watch it into examples ->
[`ModifyExamples`](../../examples/ModifyExample.md)

[**Back to info**](#info)

---

## Important notices

- **This Reference:**

To get `this` reference from target class use double cast to object:
```java
((CalculatorMod) ((Object) this));
```

- **Superclasses are not inherited:**

Super classes will not be moved to the target class, an alternative use `interface`

[**Back to info**](#info)

---

## See Also:
- [Premain API](../byteops-api-premain/README.md) — launch modification API.
- [Stubs Generator](../byteops-stubs-generator/README.md) — compile-time stubs for the modifications.
- [Examples](../../examples) - package with some examples and help how to use `api-premain` and `api-modify`

---

## License

MIT License © 2026
