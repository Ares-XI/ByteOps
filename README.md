# ByteOps (Class file transformer by annotations)

[![Java 8+](https://img.shields.io/badge/Java-8+-blue?style=flat)](https://www.oracle.com/java/technologies/javase/8-documentation.html)
[![Discord](https://img.shields.io/badge/Discord-Join-5865F2?style=flat&logo=discord&logoColor=white)](https://discord.gg/H5fX2dmE7)

---

**ByteOps** — runtime bytecode modification library for Java, built on top of `java.lang.instrument.Instrumentation`.

Perfect for:
- **Debugging & Profiling** — trace method calls, log arguments
- **Hot patching/fix** — fix bugs without restarting the application
- **Modding** — modify game or application behavior on the fly

---

## Modules:

### `byteops-api-premain` — core bootstrapping API
Used in custom Java Agents. Contains all instruments to launch ByteOps with a `PremainConfig`.

[Premain API Info →](modules/byteops-api-premain/README.md)

### `byteops-api-modify` — class modification API
Used in projects with modifications. Contains annotations for modifying classes.

[Modify API Info →](modules/byteops-api-modify/README.md)

### `byteops-stubs-generator` — compile-time stubs (Gradle plugin)
Used in projects with modifications. Generates the stubs jar with the already transformed target classes, so `javac` and the IDE see the modifications.

[Stubs Generator Info →](modules/byteops-stubs-generator/README.md)
