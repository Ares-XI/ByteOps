# ByteOps Premain API

> **Warning:** Do not launch ByteOps in Java Agents attached via the Java Attach API.
> ByteOps will not work stably because `api-modify` adds fields and methods into the target class,
> which is not supported by agents attached via Attach API (retransforming/redefining classes does not support adding fields and methods).
> In the next release, I plan to add a Proxy Mode which will work with the Java Attach API.
> Also `api-premain` exports the whole `api-modify` inside its jar to avoid module conflicts.

**api-premain** — core module for bootstrapping the ByteOps system inside Java Agents (`-javaagent`).

This module provides:
- `PremainManager` — main entry point: loads the modification configs, registers the class transformer and shuts the agent down
- `PremainConfig` — configuration of the run: agent name and version, config file name, blocked classes, log stream
- `AsmClassParser` / `AsmClassModify` / `AsmClassAnalyze` — bytecode API: parse `@Modify` class bytes into `ModifyClass`, apply them to a target class and collect the classes a class refers to

The jar is self-contained: ASM, Gson and the JetBrains annotations are shaded and relocated to `io.byteops.shadow.*`, the `io.byteops.modify.*` annotations are bundled, and the native class loader library is shipped in `native/`.

### Info:
- [Repository](#repository)
- [Dependency](#dependency)
- [Starting](#starting)
    - [PremainConfig](#premainconfig)
    - [Config file](#config-file)
    - [Stopping](#stopping)
    - [Native integrity](#native-integrity)
    - [Bytecode API](#bytecode-api)
    - [Generated names](#generated-names)
    - [Packages which blocked by default](#packages-which-blocked-by-default)
- [Example](#example)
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

---

## Dependency:

Maven:
```xml
<dependency>
    <groupId>com.github.Ares-XI.ByteOps</groupId>
    <artifactId>byteops-api-premain</artifactId>
    <version>v1.0.0-beta.0.4</version>
    <scope>compile</scope>
</dependency>
```

Gradle(groovy):
```groovy
compileOnly 'com.github.Ares-XI.ByteOps:byteops-api-premain:v1.0.0-beta.0.4'
```

Gradle(kotlin script)
```kotlin
compileOnly("com.github.Ares-XI.ByteOps:byteops-api-premain:v1.0.0-beta.0.4")
```

---

## Starting:

To start `api-premain` you need:
- `Instrumentation` (provided in Java Agents by the JVM to `premain`).
- Array of JAR libraries (`File[]`) — the application libraries.
- Array of JARs which contain modifications (`File[]`) — for example plugin jars.
- `PremainConfig` with the startup options.

Start method:
```java
io.byteops.premainapi.boot.PremainManager.initPremainApi(Instrumentation inst, File[] libs, File[] classpath, PremainConfig config);
```

| Argument    | Description |
|-------------|-------------|
| `inst`      | `Instrumentation` given to `premain`. `null` aborts the start: a `NullPointerException("Instrumentation must be not null")` is printed into `printStream` |
| `libs`      | JAR libraries of the application: their bytecode is read by the internal class loader (`JarClassLoader`), so neither the `@Modify` classes nor the modification targets are loaded by the JVM. The agent jar itself is added automatically, only `*.jar` entries are taken |
| `classpath` | JARs with modifications: every jar is scanned for the config file `<configName>.json`, and the jar which contains it becomes a class source as well (the classes of the jar are resolved by `JarClassLoader`). Empty lists print `[WARN]: Libraries are empty` / `[WARN]: ClassPath are empty` |

`initPremainApi` is guarded: while the agent is locked a repeated call is ignored until `PremainManager.shutdown()` is called. A failed start is rolled back — the transformer is not registered, everything that was opened is closed and the error stack trace is printed into `printStream`.

### PremainConfig:

`PremainConfig` has a private constructor: build it with `PremainConfig.builder(consumer)`.

| Option           | Type          | Description                                                                                  | Default Value         |
|------------------|---------------|----------------------------------------------------------------------------------------------|-----------------------|
| `name`           | `String`      | Agent name printed in the startup banner                                                     | `"ByteOps"`           |
| `version`        | `String`      | Agent version printed in the startup banner                                                  | `"1.0-alpha-build-0"` |
| `configName`     | `String`      | JSON config file name searched in every jar of `classpath` (`.json` is appended when missing) | `"byte-ops"`          |
| `blockedClasses` | `Class<?>[]`  | Classes which are protected from modification (for example the agent class itself)           | `{}`                  |
| `logParser`      | `boolean`     | If `true`, the parser logs every serialized `@Modify` class                                  | `true`                |
| `printStream`    | `PrintStream` | Where ByteOps writes logs, warnings and errors                                               | `System.out`          |

```java
PremainConfig config = PremainConfig.builder(custom -> {
    custom.name = "GammaX";
    custom.version = "1.0-alpha";
    custom.configName = "gamma";
    custom.blockedClasses = new Class<?>[]{GammaStart.class};
});
```

### Config file:

The config is start point for the modifications. Config must contain [Json](https://en.wikipedia.org/wiki/JSON) format, serialized by class `io.byteops.internal.util.ModifyConfigFormat` which contains those fields:
- `modify` — array of [`@Modify`](../byteops-api-modify/README.md#modify) classes. The classes are read as bytecode only, they are never loaded by the JVM.
- `classpath` — array of classes which ByteOps defines (`defineClass`) into an application class loader when it meets one, i.e. classes which are not loaded automatically (helpers of the modifications and so on).
- `unlock` — compile-time only field: classes which [`byteops-stubs-generator`](../byteops-stubs-generator/README.md) makes `public` for the IDE/`javac`. The runtime ignores this list.

The config is searched in every jar passed to `classpath` (`<configName>.json` entry). If such an entry is not found, `$byteops.json` is parsed automatically anyway — so a config with that name works with any `configName`.

**Example:**
```json
{
  "modify": [
    "ru.dark.gammaXTestModify.modifies.VectorModify"
  ],
  "classpath": []
}
```

### Stopping:

When ByteOps is no longer needed (for example, before unloading a plugin class loader), call:

```java
io.byteops.premainapi.boot.PremainManager.shutdown();
```

This removes the transformer, closes opened JAR files and clears runtime caches. The method is idempotent: a call on a stopped agent does nothing, and after `shutdown()` the agent may be started again with another `PremainConfig`.

### Native integrity:

Bundled native libraries are checked by SHA-256 (`native/checksums.properties`) before loading: the digest is computed from the bundled bytes and compared with the manifest entry of the selected binary. The check is advisory: a missing manifest, a missing entry or a different digest prints `[WARN]: native library is not loaded: ...` and the library is not loaded, the agent continues without the native class loader hook (operations that need it fail later with a logged error; see also `ClassLoaderExtend.defineClass`). The same `[WARN]` is printed when the selected binary cannot be loaded (`System.load` failure, for example a corrupted image) or when the architecture has no bundled binary (only x86/x64 exist: `os.arch` `amd64`/`x86_64`/`x64`/`x86`/`i386`/`i586`/`i686`, anything else such as `aarch64`/`arm64` skips the load instead of picking the x64 binary). The checksum file must be updated after rebuilding a binary (`NativeChecksumsTest` fails on a stale manifest and on a binary that is not a valid PE/ELF/Mach-O image). Release signing should be performed in CI/release infrastructure; private signing keys are not stored in the repository.

### Bytecode API:

The bytecode pipeline is available directly, without the class transformer:

```java
byte[] modifyBytes = ...; // bytes of the @Modify class
byte[] targetBytes = ...; // bytes of the target class

ModifyClass modifications = AsmClassParser.parse(modifyBytes);
byte[] modified = AsmClassModify.modify(targetBytes, modifications);
```

- `AsmClassParser.parse(byte[] bytecode)` — reads the `@Modify` class from its bytecode only (the class is never loaded), resolves the target class metadata and validates the class and its members. Errors are reported as `ModifyFormatException`; the message lists every invalid member, the original errors are attached as suppressed.
- `AsmClassModify.modify(byte[] bytecode, ModifyClass modifications)` — applies markers, `@Extend` fields/methods, `@Constructor`s, interfaces and `@Inject` methods to the target class bytecode and returns the new bytes. The input array is returned unchanged when `modifications` is `null` or the bytecode is empty; `ModifyFormatException` is thrown when the bytecode does not belong to the modification target.
- `AsmClassAnalyze.getClassPaths(byte[] bytecode)` — returns the internal names of the classes the bytecode refers to: super type, interfaces, types of fields/methods/annotations (including annotation values, defaults and enum types), instructions, `try/catch` handlers, invokedynamic/`Handle`/`ConstantDynamic` constants and local variable tables.
- `AsmClassAnalyze.getClassPathsRecursive(byte[] bytecode, ClassLoader loader, String currentTargetClass)` — walks those references recursively: a class which cannot be loaded by `loader` but is found in the agent libraries is added to the result, the target itself, the JDK (`java/`, `jdk/`, `sun/`, `javax/`), `io/byteops/`, Gson, ASM and the annotation packages are skipped.
- Bytecode of the `@Modify` class and of the target class is resolved from the agent libraries (`JarClassLoader`) and then from the class path (`ClassLoader.getSystemResourceAsStream`).

### Generated names:

Everything ByteOps adds to a target class must have the same name in the runtime agent and in the compile-time stubs ([`byteops-stubs-generator`](../byteops-stubs-generator/README.md)), otherwise the compiled code would refer to members the instrumented class does not have:

- `@Extend` field declared `public` — keeps its declared name (it is a part of the public API of the target class);
- `@Extend` field declared non-public — gets a deterministic suffix: `name$<16 hex>`, where the hex is `sha256(targetInternalName + "#" + fieldName + ":" + fieldDescriptor)` cut to 16 characters. The access modifier of the field is preserved (`private`, `protected` or package-private), so such a field stays inaccessible from other classes, but the name is stable between processes;
- `@Extend` method and `@Constructor` — keep their declared names;
- `@Inject` — generates a private helper method `injector$<random uuid>` inside the target class. The helper is called only from the injected snippet generated in the same run, so its name is random on purpose and is not a part of the API.

### Packages which blocked by default:
```
"java/**"
"jdk/**"
"sun/**"
"com/google/gson/**"
"org/intellij/**"
"org/jetbrains/**"
"org/objectweb/asm/**"
"io/byteops/**"
```

In addition:
- classes listed in `PremainConfig.blockedClasses` are never modified;
- the bootstrap class loader (`loader == null`) is not supported (`bootstrap class loader is not supported for <class>`);
- retransformation is not supported (`retransformation is not supported for <class>`), i.e. classes loaded before the agent start are left untouched.

---

## Example:

### Java Agent main class:

```java
package io.gammax;

import io.byteops.premainapi.boot.PremainConfig;
import io.byteops.premainapi.boot.PremainManager;

import java.io.File;
import java.io.IOException;
import java.lang.instrument.Instrumentation;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

public class GammaStart {
    public static void premain(String args, Instrumentation instrumentation) {
        List<File> libs = new ArrayList<>();
        List<File> classpath = new ArrayList<>();

        //Get all jar files(recursive) in those folders:
        String[] extraDirs = {"libraries", "cache", "versions"};
        for (String extraDir : extraDirs) {
            try (Stream<Path> stream = Files.walk(Paths.get(extraDir)).filter(Files::isRegularFile).filter(path -> path.toString().endsWith(".jar"))) {
                stream.forEach(path -> libs.add(path.toFile()));
            } catch (IOException e) {
                e.printStackTrace(System.err);
            }
        }

        //Get all jar files(not recursive) in "plugin" folder:
        try (Stream<Path> stream = Files.list(Paths.get("plugins"))) {
            stream.filter(Files::isRegularFile).filter(path -> path.toString().endsWith(".jar")).forEach(path -> classpath.add(path.toFile()));
        } catch (IOException e) {
            e.printStackTrace(System.err);
        }

        //Launch ByteOps with the config
        PremainManager.initPremainApi(
                instrumentation, //Provided instrumentation
                libs.toArray(new File[0]), //Jar libraries
                classpath.toArray(new File[0]), //Jars with modifications
                PremainConfig.builder(config -> {
                    config.name = "GammaX"; //Agent name
                    config.version = "1.0-alpha"; //Agent version
                    config.configName = "gamma"; //Json name which will be searched in the jars
                    config.blockedClasses = new Class<?>[]{GammaStart.class}; //Blocked class
                })
        );
    }
}
```

### Command to start:

To start application with Java Agent you need add JVM flag to start(`-javaagent:your-agent.jar`).

Default start:

```
java -jar application.jar
```

Start with Java Agent:

```
java -javaagent:GammaX-1.0.jar -jar application.jar
```

### Output:
```
=====================================
|| GammaX started! Version: 1.0-alpha
=====================================
Find <n> gamma.json files
Start parsing
...
...
```

`<n>` -> count of parsed files

---

## See Also:
- [Modify API](../byteops-api-modify/README.md) — annotation-based modification API
- [Stubs Generator](../byteops-stubs-generator/README.md) — compile-time stubs for the modifications
- [Examples](../../examples) — package with some examples and help how to use `api-premain` and `api-modify`

---

## License:

MIT License © 2026