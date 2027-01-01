# ByteOps Stubs Generator

> **Note:** This module is a compile-time tool only.
> The runtime is not touched: the transformations are applied by the Java Agent ([`api-premain`](../byteops-api-premain/README.md)) as before.

**byteops-stubs-generator** — Gradle plugin (`id = io.byteops.sourcebuilder`) with the task `generateStubs`.

ByteOps is a runtime transformer: the modifications are not visible in the sources, so the code has to use casts, accessor interfaces and other tricks which move the errors to the runtime. The plugin solves it: it runs the very same bytecode transformer as the runtime agent over the dependencies of the project and writes a **stubs jar** — a jar which contains the already modified target classes (`@Visible`/`@Mutable`, `@Extend` fields/methods, `@Constructor`s, `@Inject`, implemented interfaces) plus the classes listed in `unlock` made `public`. The stubs jar is put **first** on the compile classpath, so `javac` and the IDE see the modifications: casts are not needed, `@Extend` members and new constructors are visible as if they were declared in the original library.

### Info:
- [What it does](#what-it-does)
- [Requirements](#requirements)
- [Installation](#installation)
- [Configuration](#configuration)
    - [Config file](#config-file)
- [Tasks](#tasks)
- [Pipeline](#pipeline)
- [Artifacts](#artifacts)
- [Example](#example)
- [CLI](#cli)
- [Exit codes](#exit-codes)
- [Limitations](#limitations)
- [See Also](#see-also)

---

## What it does

- **Compiles the `@Modify` classes** of the project and parses them into `ModifyClass` bundles (the same parser as the runtime agent, only with a parser which also sees the classes of the project).
- **Transforms the dependencies**: every target class gets the modifications of its bundles applied, every `unlock` class is made `public` (its `InnerClasses` entry included, the members are not touched).
- **Writes the stubs jar** `build/byteops/stubs/byteops-stubs-1.0.0.jar` with the transformed classes only and puts it first on the compile classpath (the original jars stay behind it).
- **Does not touch `runtimeClasspath`** — at runtime the agent does the same work.

---

## Requirements

| Requirement | Why |
|-------------|-----|
| Gradle 8.11+ (built against `gradle-api` 8.11.1) | the plugin uses `Property`/`Provider`/configuration-cache-safe task setup and declares no dependencies on the resolvable `compileClasspath` configuration (Gradle 9 compatible) |
| JVM 8+ for the Gradle daemon | the plugin and the `byteops-api-premain` jar it shades are compiled for Java 8 (`-source`/`-target` 1.8, class file major 52); Gradle 9 itself requires Java 17+ |
| JDK (not a JRE) | the `@Modify` classes are compiled with `javax.tools.JavaCompiler` inside the generator |
| [`byteops-api-modify`](../byteops-api-modify/README.md) | the annotations (`@Modify`, `@Extend`, `@Inject`, ...) used by the modification classes |

---

## Installation

The plugin is published on JitPack: every module of the repository is available as `com.github.Ares-XI.ByteOps:<module>:<git-tag>` and the version is the git tag itself (for example `v1.0.0-beta.0.4`). The plugin publishes no Gradle marker artifact (`io.byteops.sourcebuilder:io.byteops.sourcebuilder.gradle.plugin`), so it is mapped to the jar coordinates with `useModule` — without that mapping Gradle fails to resolve the plugin. The jar is self-contained (the `byteops-api-premain` internals with the shaded ASM and Gson are inside) and its POM declares no runtime dependencies.

Groovy:

- `settings.gradle`:
```groovy
pluginManagement {
  repositories {
    mavenLocal()
    maven { url = uri("https://www.jitpack.io") }
    gradlePluginPortal()
    mavenCentral()
  }
  resolutionStrategy {
    eachPlugin {
      if (requested.id.id == "io.byteops.sourcebuilder") {
        useModule("com.github.Ares-XI.ByteOps:byteops-stubs-generator:v1.0.0-beta.0.4")
      }
    }
  }
}
```

- `build.gradle`:
```groovy
plugins {
    id 'java'
    id 'io.byteops.sourcebuilder' version 'v1.0.0-beta.0.4'
}

byteops {
    configName = 'gamma.json' // default: "$byteops.json"
}
```

Kts:

- `settings.gradle.kts`:
```kts
pluginManagement {
    repositories {
        mavenLocal()
        maven("https://jitpack.io")
        mavenCentral()
        gradlePluginPortal()
    }
    resolutionStrategy {
        eachPlugin {
            if (requested.id.id == "io.byteops.sourcebuilder") {
                useModule("com.github.Ares-XI.ByteOps:byteops-stubs-generator:${requested.version}")
            }
        }
    }
}
```

- `build.gradle.kts`:
```kts
plugins {
    java
    id("io.byteops.sourcebuilder") version "v1.0.0-beta.0.4"
}

repositories {
    mavenLocal()
    mavenCentral()
    maven("https://jitpack.io")
}

dependencies {
    compileOnly("com.github.Ares-XI.ByteOps:byteops-api-modify:v1.0.0-beta.0.4")
}

byteops {
    configName = "gamma.json" // default: "$byteops.json"
}
```

---

## Configuration:

The plugin adds the extension `byteops` (`io.byteops.sourcebuilder.ByteOpsExtension`):

| Property     | Type               | Description                                                                                                 | Default Value     |
|--------------|--------------------|-------------------------------------------------------------------------------------------------------------|-------------------|
| `configName` | `Property<String>` | Name of the ByteOps config searched in the main resources of the project. `.json` is appended when missing | `"$byteops.json"` |

The config is looked up in `sourceSets.main.resources.srcDirs` (`src/main/resources` by default). When the file is missing the plugin fails the configuration with `ByteOps config '<name>' was not found in main resources ...`.

### Config file:

The config is the same file the runtime agent reads: [Json](https://en.wikipedia.org/wiki/JSON), class `io.byteops.internal.util.ModifyConfigFormat`.

| Field       | Used by the generator | Description |
|-------------|-----------------------|-------------|
| `modify`    | yes | FQN of [`@Modify`](../byteops-api-modify/README.md#modify) classes. Their bundles are applied to the target classes of the classpath |
| `unlock`    | yes | Classes made `public` in the stubs jar. Accepted forms: binary name (`a.b.C`), nested class with dots (`a.b.Outer.Inner`) and the internal name (`a/b/C`). Only the class access flags are changed (and its own `InnerClasses` entry), the members are untouched. This is a **compile-time** feature: the runtime agent ignores `unlock` |
| `classpath` | no  | Runtime-only field (classes which the agent defines into the application class loader). The generator never reads it |

**Example:**
```json
{
  "modify": [
    "ru.dark.gammaXTestModify.modifies.VectorModify"
  ],
  "unlock": [
    "io.byteops.internal.format.functional.inject.LocalSlots"
  ]
}
```

Entries are trimmed, blanks are rejected (`empty entry in '<field>' list of <file>`), duplicates are removed, the order of the config is preserved.

---

## Tasks:

| Task               | Type       | Group    | Description |
|--------------------|------------|----------|-------------|
| `byteopsClasspath` | `Sync`     | `byteops` | Copies the jars of `configurations.compileClasspath` into `build/byteops/classpath`. The stubs jar itself is excluded (`byteops-stubs*.jar`), otherwise the generator would scan its own previous output |
| `generateStubs`    | `JavaExec` | `byteops` | Runs `io.byteops.sourcebuilder.StubGeneratorCli` with the config, the classpath directory, the source roots, the modify-classes directory, the output directory and `build/classes/java/main`. Depends on `byteopsClasspath` |

```bash
./gradlew generateStubs
```

`generateStubs` can be started by hand (terminal or a Run Configuration in the IDE), and it is also a dependency of `compileJava` and `compileTestJava`, so a regular `./gradlew build` regenerates the stubs before compiling.

Inputs and outputs are declared for the task: the config file and the source roots are inputs, `build/byteops/stubs` is the output, so the task is up-to-date when nothing changed.

---

## Pipeline:

```
./gradlew generateStubs

Gradle (StubsGeneratorPlugin):
  byteopsClasspath (Sync)   configurations.compileClasspath -> build/byteops/classpath/   (byteops-stubs*.jar excluded)
  generateStubs (JavaExec)  classpath = plugin jar + build/byteops/classpath
                            args = <config.json> <classpathDir> <sourceDirs> <modifyClassesDir> <outputDir> [<projectClassesDir>]
                            dependsOn(byteopsClasspath)
  afterEvaluate:
    stubs = files(build/byteops/stubs/byteops-stubs-1.0.0.jar, build/byteops/modify-classes)
    sourceSets.main.compileClasspath = stubs + configurations.compileClasspath
    sourceSets.test.compileClasspath = stubs + configurations.testCompileClasspath
    compileJava / compileTestJava    = the same classpath + dependsOn(generateStubs)

CLI (StubGeneratorCli -> StubGenerator):
  1. ByteOpsConfigParser   config.json -> ModifyConfigFormat { modify[], unlock[], classpath[] (ignored) }
  2. ModifyClassCompiler   modify[] (FQN) -> source in <sourceDirs> -> javax.tools.JavaCompiler
                             -classpath <jars of classpathDir> (+ <projectClassesDir>, when it exists)
                             -sourcepath <sourceDirs> -d <modifyClassesDir> -proc:none -nowarn -encoding UTF-8
                             no source -> the precompiled .class from the jars of <classpathDir>
  3. ModifyClassRegistry   ModifyClassBuilder(parser) -> Map<internal target, List<ModifyClass>> (config order)
                             + Set<internal unlock> (UnlockedClasses.normalize)
  4. ByteOpsJarManager + ByteOpsClassTransformer: walk the jars of <classpathDir> (by file name, the first wins):
                             target  -> AsmClassModify.modify(bytes, bundle) for every bundle in order
                                        (a failing bundle -> WARN + only that bundle is rolled back)
                             unlock  -> MarkerModifier: the class becomes public (+ its InnerClasses entry)
                             other   -> not copied (the original jars stay on the classpath)
  5. StubsJarWriter        <outputDir>/byteops-stubs-1.0.0.jar: manifest + the transformed classes only,
                             the output directory is cleaned first, entry timestamps are fixed (0)
  6. Summary log           jars / scanned classes+resources / stubs entries / transformed / unlocked / warnings
```

---

## Artifacts:

| Path | Content |
|------|---------|
| `build/byteops/classpath/` | copies of the jars of `compileClasspath` (the stubs jar is excluded) — the input of the generator |
| `build/byteops/modify-classes/` | compiled `@Modify` classes and the accessor interfaces generated for them (`VectorAccessor` and friends) — added to the compile classpath |
| `build/byteops/stubs/byteops-stubs-1.0.0.jar` | the stubs jar: manifest + the transformed classes only |

How the stubs jar gets onto the compile classpath:

- the jar is published into the local `flatDir` repository `build/byteops/stubs` and consumed as the module `io.byteops:byteops-stubs:1.0.0`; the dependency lives in the declarable configuration `byteopsStubs`, which `compileClasspath` and `testCompileClasspath` extend (Gradle 9 does not allow dependencies to be declared against the resolvable `compileClasspath` configuration). A module dependency (unlike a bare `files(...)` entry) is matched to its file by IntelliJ and keeps the position the file has on the classpath, i.e. the first one — so the transformed class wins over the original one in the IDE as well;
- `sourceSets.main.compileClasspath` (and `test`) is set to `files(stubs jar, modify-classes) + original classpath`: the stubs jar goes first, the original jars stay behind it, so everything the stub does not contain (it holds the transformed classes only) remains resolvable for the compiler and the IDE;
- `compileJava` and `compileTestJava` get the same classpath and `dependsOn(generateStubs)`;
- while the stubs jar does not exist yet, the plugin writes an empty placeholder jar (manifest only) into `build/byteops/stubs`, otherwise resolving the `io.byteops:byteops-stubs` module during the configuration phase would fail;
- `runtimeClasspath` is not changed: at runtime the agent (`api-premain`) does the same transformations.

---

## Example:

### Modification

`src/main/java/ru/dark/gammaXTestModify/modifies/VectorModify.java`:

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

`src/main/resources/gamma.json`:

```json
{
  "modify": [
    "ru.dark.gammaXTestModify.modifies.VectorModify"
  ]
}
```

### Before `generateStubs`

Every modification has to be reached through an accessor interface and a cast, and errors are moved to the runtime:

```java
public interface VectorAccessor {
    String getName_903e8i2193u20193u02918();
    double getMyCustomValue_903e8i2193u20193u02918();
    void setMyCustomValue_903e8i2193u20193u02918(double newMyCustomValue);
}
```

```java
Vector test = new Vector();
if (test instanceof VectorAccessor accessor) {
    System.out.println("name value: " + accessor.getName_903e8i2193u20193u02918());
    accessor.setMyCustomValue_903e8i2193u20193u02918(123213);
    System.out.println("new my custom value: " + accessor.getMyCustomValue_903e8i2193u20193u02918());
    accessor.myInvoke_d21bh789d2h198pdhj189dh12890d();
}
```

### After `./gradlew generateStubs`

The target class of the stubs jar already has the constructor, the fields and the methods, so the casts and the accessor interface are not needed anymore:

```java
Vector test = new Vector("a"); // @Constructor of VectorModify
test.x = 1; // @Provide @Visible field of Vector

test.myCustomValue_903e8i2193u20193u02918 = 5; // @Extend public field
test.setMyCustomValue_903e8i2193u20193u02918(123213); // @Extend method
System.out.println(test.getMyCustomValue_903e8i2193u20193u02918());
System.out.println("name: " + test.getName_903e8i2193u20193u02918());
```

> A non-public `@Extend` field keeps its access modifier and gets a deterministic suffix `name$<16 hex>` (see [Generated names](../byteops-api-premain/README.md#generated-names)), so it is not reachable from other classes: use an `@Extend` method of the modification (or the accessor interface) to read and write it.

### `unlock`

`unlock` makes a class of a dependency `public` in the stubs jar, so the project can compile against internal classes of a library:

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

Only the class access flags and its own `InnerClasses` entry are changed, the members are left as they are. The list is compile-time only: the runtime agent ignores it, so at runtime the class is still package-private (the access will fail if the original class is not `public`).

---

## CLI:

The plugin runs the generator as a separate process (`JavaExec`, main class `io.byteops.sourcebuilder.StubGeneratorCli`), but the CLI can be used directly, without Gradle:

```bash
java -cp byteops-stubs-generator-v1.0.0-beta.0.4.jar io.byteops.sourcebuilder.StubGeneratorCli \
    <configFile> <classpathDir> <sourceDirs> <modifyClassesDir> <outputDir> [<projectClassesDir>]
```

| Argument           | Description |
|--------------------|-------------|
| `configFile`       | ByteOps config (json with `modify`/`unlock`) |
| `classpathDir`     | directory with the dependency jars |
| `sourceDirs`       | project source roots, separated by `File.pathSeparator` (`;` on Windows, `:` on Linux/macOS) |
| `modifyClassesDir` | output directory for the compiled `@Modify` classes; cleaned before compiling |
| `outputDir`        | output directory for `byteops-stubs-1.0.0.jar`; cleaned before writing |
| `projectClassesDir`| optional: directory with the compiled project classes (`build/classes/java/main`). A missing directory is not an error: `project classes directory not found, ignoring: ...` is printed and the generator continues |

The jar is self-contained (the `byteops-api-premain` internals with the shaded ASM are inside), so nothing else has to be added to `-cp`. The log goes to stdout, warnings and errors to stderr, every line is prefixed with `[byteops-stubs] ` (`[byteops-stubs] WARN ...`, `[byteops-stubs] ERROR ...`).

Example:
```
[byteops-stubs] config            = .../src/main/resources/gamma.json
[byteops-stubs] modify classes    = [ru.dark.gammaXTestModify.modifies.VectorModify]
[byteops-stubs] target            = org.bukkit.util.Vector <- [ru.dark.gammaXTestModify.modifies.VectorModify]
[byteops-stubs] registry          = 1 target(s), 1 bundle(s), 0 unlock(s)
[byteops-stubs] jars              = 2
[byteops-stubs] stubs jar         = .../build/byteops/stubs/byteops-stubs-1.0.0.jar
[byteops-stubs] stubs entries     = 1 (scanned 812 classes and 340 resources in 9020 classpath entries)
[byteops-stubs] transformed       = 1 class(es) from 1 target(s)
[byteops-stubs] unlocked          = 0 class(es)
[byteops-stubs] warnings          = 0
```

## Exit codes:

| Code | Constant            | Meaning |
|------|---------------------|---------|
| 0    | `EXIT_OK`           | the stubs jar is written |
| 1    | `EXIT_ARGUMENTS`    | 5 or 6 arguments were not passed (the usage is printed) |
| 2    | `EXIT_MISSING`      | the config file, the classpath directory or every source directory is missing |
| 3    | `EXIT_CONFIG`       | the config is empty, is not a valid JSON, or `modify`/`unlock` contains an empty entry |
| 4    | `EXIT_COMPILE`      | a `@Modify` class cannot be compiled or resolved (no source and no `.class` in the jars), or there is no system Java compiler (a JRE instead of a JDK) |
| 5    | `EXIT_PARSE`        | a `@Modify` class is not a valid modification (the message lists every invalid member) or its target cannot be resolved |
| 6    | `EXIT_IO`           | a directory or a jar cannot be read, written or cleaned |

A failure of the pipeline is reported as `io.byteops.sourcebuilder.StubGenerationException` — a `RuntimeException` which carries `exitCode()`. `StubGeneratorCli.main` passes the code to `System.exit`, so a failed `generateStubs` fails the Gradle build with the message of the exception.

---

## Limitations:

- **Targets come from the dependencies only.** The classes of the project itself are never put into the stubs jar, so `@Modify` over the project class gives nothing.
- **A `@Modify` class must live in `src/main/java`** of the project (or be precompiled in a jar of the classpath). It is compiled with `-classpath <dependency jars> + build/classes/java/main`, `-sourcepath <source dirs>`, `-proc:none`, `-nowarn`, `-encoding UTF-8`. A `@Modify` class which uses the project classes that need the stubs themselves fails the compilation of the generator (fail fast).
- **The stubs jar holds the transformed classes only** (`@Modify` targets and `unlock` classes). The original jars stay on the compile classpath behind it, so `module-info.class`, the multi-release tree `META-INF/versions/**` and the signature files of the original jars are not lost. Service entries of the originals are not read by the generator either.
- **The order of the jars is the file name order**; when two jars define the same class, the first one wins (the stubs jar is first on the classpath).
- **`unlock` changes the class only**, its members are untouched, and it is a compile-time feature: the runtime agent ignores the list.
- **A non-public `@Extend` field is not a part of the API**: it keeps its access modifier and its name gets the deterministic suffix `name$<16 hex>`; use an `@Extend` method (or the accessor interface) to work with it. A `public` `@Extend` field keeps the declared name.
- **The jar is not byte-reproducible**: the entry order and the timestamps are fixed (`0`), but an `@Inject` modification generates `injector$<random uuid>` helper methods inside the target class, so the bytes of such a class differ between the runs.
- **An `@Extend` method or constructor with a lambda/anonymous class** may refer to `ModifyClass$1`; it does not matter for compilation (method bodies are not resolved) — at runtime the classes of the modification are in the jar of the user's plugin.
- **ASM:** the generator never references `org.objectweb.asm` — only the relocated `io.byteops.shadow.asm` of the premain jar is used, so no ASM version of the Gradle daemon is in conflict. The plugin jar shades `byteops-api-premain` (which brings its own shaded Gson/ASM) and Gson for the config parsing.
- **Reflection bridge to the premain internals:** the generator installs its `ClasspathClassParser` and `GeneratorClassLoader` into the private static slots of the premain classes (`AsmClassParser.instance`, `JarClassLoader.instance`), because the public setters accept only classes from `io.byteops.shadow`. If those fields are renamed or removed in premain, the generator fails with `EXIT_IO` (`failed to install the class parser` / `failed to install the generator class loader`). The same bridge is why the generator has to run inside the plugin jar (the premain classes are shaded into it).
- **The task is configuration-cache friendly:** everything the task needs (the config file, the source roots, the directories) is resolved at configuration time — neither a `SourceSet` nor a project-bound provider is stored in the task state, and there is no `doFirst` action.
- **Warnings do not fail the build:** a target class or an `unlock` class which was not found in the classpath, or a `@Modify` bundle which failed to apply (it is rolled back), is reported with `[byteops-stubs] WARN ...` and counted in `warnings`; the exit code stays 0.

---

## See Also:
- [Modify API](../byteops-api-modify/README.md) — annotation-based modification API (`@Modify`, `@Provide`, `@Extend`, `@Constructor`, `@Inject`, ...)
- [Premain API](../byteops-api-premain/README.md) — the runtime Java Agent which applies the same modifications at runtime
- [Examples](../../examples) — package with some examples and help how to use `api-premain` and `api-modify`

---

## License:

MIT License © 2026
