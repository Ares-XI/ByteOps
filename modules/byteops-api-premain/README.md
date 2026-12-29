# ByteOps Boot API

> **Warning:** Do not launch ByteOps in Java Agents attached via the Java Attach API.
> ByteOps will not work stably because `api-modify` adds fields and methods into the target class,
> which is not supported by agents attached via Attach API (retransforming/redefining classes does not support adding fields and methods).
> In the next release, I plan to add a Proxy Mode which will work with the Java Attach API.
> Also `api-boot` export all `api-modify` to avoid module conflicts.

**api-boot** — core module for bootstrapping the ByteOps system inside Java Agents.

This module provides:
- `PremainManager` — main entry point for initialization
- `PremainConfig` — configuration nodes for customizing behavior
- `AsmClassParser` / `AsmClassModify` — bytecode API: parse `@Modify` class bytes into `ModifyClass` and apply them to a target class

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
    <artifactId>byteops-api-boot</artifactId>
    <version>v1.0.0-alpha.2</version>
    <scope>compile</scope>
</dependency>
```

Gradle(groovy):
```groovy
implementation 'com.github.Ares-XI.ByteOps:byteops-api-boot:v1.0.0-alpha.2'
```

Gradle(kotlin script)
```kotlin
implementation("com.github.Ares-XI.ByteOps:byteops-api-boot:v1.0.0-alpha.2")
```

---

## Starting:

To start `api-boot` you need:
- Instrumentation (provided in Java Agents)
- Array of JAR libraries (`File[]`).
- Array of JARs which contain modifications(`File[]`).
- Array of flags to start(`BootFlag[]`).

Start method:
```
io.byteops.boot.BootManager.init(Instrumentation inst, File[] libs, File[] classpath, BootFlag... args)
```

### Stopping:

When ByteOps is no longer needed (for example, before unloading a plugin class loader), call:

```java
io.byteops.boot.BootManager.shutdown();
```

This removes the transformer, closes opened JAR files and clears runtime caches. The method is idempotent.

### Native integrity:

Bundled native libraries are checked by SHA-256 (`native/checksums.properties`) before loading: the digest is computed from the bundled bytes and compared with the manifest entry of the selected binary. The check is advisory: a missing manifest, a missing entry or a different digest prints `[WARN]: native library is not loaded: ...` and the library is not loaded, the boot continues without the native class loader hook (operations that need it fail later with a logged error; see also `ClassLoaderExtend.defineClass`). The same `[WARN]` is printed when the selected binary cannot be loaded (`System.load` failure, for example a corrupted image) or when the architecture has no bundled binary (only x86/x64 exist: `os.arch` `amd64`/`x86_64`/`x64`/`x86`/`i386`/`i586`/`i686`, anything else such as `aarch64`/`arm64` skips the load instead of picking the x64 binary). The checksum file must be updated after rebuilding a binary (`NativeChecksumsTest` fails on a stale manifest and on a binary that is not a valid PE/ELF/Mach-O image). Release signing should be performed in CI/release infrastructure; private signing keys are not stored in the repository.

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
- Bytecode of the `@Modify` class and of the target class is resolved from the agent libraries (`JarClassLoader`) and then from the class path (`ClassLoader.getSystemResourceAsStream`).

### Flags to start:

| Flag                                        | Description                                                         | Cardinality                                              | Default Value          |
|---------------------------------------------|---------------------------------------------------------------------|----------------------------------------------------------|------------------------|
| `BootFlag.Name(String name)`                | Sets the agent name                                                 | Once (last wins)                                         | `"ByteOps"`            |
| `BootFlag.Version(String version)`          | Sets the agent version                                              | Once (last wins)                                         | `"1.0-alpha-build-0"`  |
| `BootFlag.ConfigName(String name)`          | JSON config filename in JARs with modifications                         | Once (last wins)                                         | `"byte-ops"`           |
| `BootFlag.BlockedClass(Class<?> classRef)`  | add a class that will be protected from modification                | Multiple(one boot flag(blockedClass) -> +1 blockedClass) | See default list below |
| `BootFlag.LogParser(boolean b)`             | if `true`, parser will log info about serializing `@Modify classes` | Once (last wins)                                         | `true`                 |
| `BootFlag.PrintedStream(PrintStream stream)` | Sets the PrintStream where byteops will write log/warns/errors      | Once (last wins)                                         | `System.out`           |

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

---

## Example:

### Java Agent main class:

```java
package io.gammax;

import io.byteops.boot.BootManager;
import io.byteops.boot.BootFlag;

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
        
        //Launch ByteOps with args
        BootManager.init(
                instrumentation, //Provided instrumentation 
                libs.toArray(new File[0]), // Jar libraries
                classpath.toArray(new File[0]), //Jars with modifications
                new BootFlag.Name("GammaX"), //Argument of name
                new BootFlag.Version("1.0-alpha"), //Argument of Version
                new BootFlag.ConfigName("gamma"), //Argument of json name which will be searched 
                new BootFlag.BlockedClass(GammaStart.class) //Argument of blocked class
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
- [Examples](../../examples) - package with some examples and help how to use `api-boot` and `api-modify`

---

## License:

MIT License © 2026
