# План — `byteops-stubs-generator` (Gradle-плагин `generateStubs`)

> Рабочий документ по реализации модуля. Идея и примеры — в `about_byteops-stubs-generator.md`.
> Состояние остальных модулей/шагов — в `handoff.md`, находки — в `audit.md`.

- **Дата:** 30.12.2026
- **Приоритеты этапов (изменено 30.12.2026):** сначала **настройка плагина** (этап 1), затем **компилятор modify-классов** (этап 2), дальше — как было (реестр → трансформация → проверка → тесты)
- **Базовая ревизия:** `f0693eb` + незакоммиченный WIP (`ModifyConfigFormat` + `unlock`, скелет `modules/byteops-stubs-generator`, `about_byteops-stubs-generator.md`)
- **Сборка модуля:** Maven-реактор, `com.github.Ares-XI:byteops-stubs-generator:1.0.0` (деплой в `mavenLocal` — на владельце)

---

## 1. Что делаем

`byteops-stubs-generator` — **Gradle-плагин** (`id = io.byteops.sourcebuilder`) с ручной задачей `generateStubs`.
Он отвечает за **трансформацию зависимостей**: тем же байткод-трансформером, что и в рантайме (`byteops-api-premain`), собирает «стабы» — jar'ы, в которых таргет-классы уже модифицированы (`@Visible`/`@Mutable`, `@Extend`-поля/методы, `@Constructor`, `@Inject`, реализации интерфейсов) плюс `unlock`-классы сделаны `public`. Эти jar'ы подставляются проекту **на этапе компиляции** вместо оригинальных зависимостей — IDE и `javac` видят изменения, касты не нужны.

Рантайм не трогаем: там работает javaagent (`byteops-api-premain`), а `classpath` в конфиге (`ModifyConfigFormat.classpath`) — рантаймовая штука (проброс классов в нужные класслоадеры) и генератором не читается.

**Итог для пользователя:**

```gradle
plugins { id("io.byteops.sourcebuilder") version "1.0.0" }   // через buildscript/mavenLocal

byteops { configName = "gamma.json" }   // конфиг из src/main/resources, по умолчанию "$byteops.json"

// ./gradlew generateStubs  — вручную (Run Configuration в IDEA или терминал)
// после этого компиляция идёт против build/byteops/stubs/byteops-stubs.jar
```

---

## 2. Пайплайн

```
./gradlew generateStubs

Gradle (StubsGeneratorPlugin):
  byteopsClasspath (Sync)   configurations.compileClasspath -> build/byteops/classpath/   (все зависимости)
  generateStubs (JavaExec)  classpath = jar плагина + build/byteops/classpath
                            args = <config.json> <classpathDir> <sourceDirs> <modifyClassesDir> <outputDir> [<projectClassesDir>]
                            dependsOn(byteopsClasspath)
  после (afterEvaluate):
    sourceSets.main.compileClasspath = files(build/byteops/stubs/byteops-stubs.jar)
    sourceSets.test.compileClasspath = files(стаб) + main.output + configurations.testCompileClasspath
    то же прокидывается в compileJava / compileTestJava (JavaCompile.setClasspath)
  runtimeClasspath не трогаем (там агент)

CLI (StubGeneratorCli -> StubGenerator):
  1. ByteOpsConfigParser: config.json -> ModifyConfigFormat { modify[], unlock[], classpath[] (игнорируется) }
  2. ModifyClassCompiler: modify[] (FQN) -> исходник в <sourceDirs> -> javax.tools.JavaCompiler
       -classpath <classpathDir>/* (+ <projectClassesDir>, если есть)
       -sourcepath <sourceDirs>  -d <modifyClassesDir>  -proc:none  -nowarn  -encoding UTF-8
       (исходника нет -> берём готовый .class из <classpathDir>)
  3. ModifyClassRegistry: AsmClassParser.parse(bytes) -> ModifyClass
       -> Map<internal target, List<ModifyClass>> (в порядке конфига) + Set<internal unlock>
  4. ByteOpsJarManager + ByteOpsClassTransformer: обход всех jar из <classpathDir>, запись за записью:
       target      -> AsmClassModify.modify(bytes, bundle) для каждого бандла по порядку
                      (ошибка бандла -> откат к предыдущим байтам + WARN, как в рантайме)
       unlock      -> MarkerModifier(<class @Visible flags>) -> public (InnerClasses-запись тоже)
       прочее      -> как есть (ресурсы копируются)
  5. StubsJarWriter: <outputDir>/byteops-stubs.jar (merged, все зависимости)
       фильтр: MANIFEST.MF, META-INF/*.SF|*.DSA|*.RSA, module-info.class, META-INF/versions/**
       дедупликация по имени записи (первый выигрывает), фиксированное время записей
  6. Итоговый лог: jars/classes/transformed/unlocked/warnings
```

---

## 3. Зафиксированные решения

| Вопрос | Решение |
|---|---|
| Сборка модуля | Maven-модуль реактора (как сейчас); `dev.gradleplugins:gradle-api:8.11.1` (provided) |
| Что такое стаб | **Один merged jar** `build/byteops/stubs/byteops-stubs.jar` — все зависимости `compileClasspath` с трансформированными классами |
| Подмена | `sourceSets.main.compileClasspath` (+ `test`) и `compileJava`/`compileTestJava`; `runtimeClasspath` не трогаем |
| Цикл `generateStubs` ↔ `compileJava` | Задача **ручная**, `compileJava` от неё не зависит; «текущий проект» в компиляции modify-классов = `-sourcepath` (`src/main/java`) + `build/classes/java/main`, если он есть |
| Ошибки компиляции/парсинга modify-класса | fail fast (задача падает, стабы не пишутся) |
| Ошибка трансформации отдельного `@Modify`-бандла | откат бандла + WARN (семантика как у `ShadowModifyTransformer`) |
| `unlock` | только класс (`public`) + его запись `InnerClasses`; члены не трогаем; имена `Outer$Inner` и `Outer.Inner` |
| `classpath` в JSON | остаётся в `ModifyConfigFormat` (рантайм), генератор его не читает |
| Имена | плагин `io.byteops.sourcebuilder.StubsGeneratorPlugin`, id `io.byteops.sourcebuilder`, CLI `io.byteops.sourcebuilder.StubGeneratorCli` |
| Парсинг/трансформация | Трансформация — `premainapi.AsmClassModify.modify(byte[], ModifyClass)` (без `ShadowModifyTransformer`/`JarClassLoader` — они требуют инициализированного агента). **Парсинг (изменено 31.12.2026):** `ModifyClassBuilder` + собственный `ClasspathClassParser` (резолв из `modifyClassesDir` → `projectClassesDir` → jar'ов `classpathDir`), т.к. `premainapi.AsmClassParser.parse` резолвит только системным загрузчиком и не видит классы проекта (`VectorAccessor`), а CLI тогда требовал бы зависимости в `-cp`. **Мост к premain-интерналиям (добавлено 31.12.2026, этап 4):** `ClasspathClassParser.install()` кладёт парсер в `AsmClassParser.instance`, `GeneratorClassLoader` (extends `JarClassLoader`) — байты modify-классов в `byteCache` и себя в `JarClassLoader.instance`; оба слота — рефлексией, т.к. premain-сеттеры принимают только классы из `io.byteops.shadow` |
| Формат исходников | не трогаем — стабы это байткод (jar), а не переписанные `.java` |
| Порядок этапов | 1 (плагин) → 2 (компилятор) → 3 → 4 → 5 (проверка) → 6 (тесты/README) |

---

## 4. Этапы

Легенда: `[ ]` не начато · `[~]` в работе · `[x]` готово · `[!]` заблокировано

### Этап 1 — настройка плагина (делаем первым) — [x] выполнено 30.12.2026
- [x] **1.1** `modules/byteops-stubs-generator/pom.xml`: зависимости: `byteops-api-premain:1.0.0` (compile) **с исключениями** `org.ow2.asm:*`, `org.jetbrains:annotations`, `com.google.code.gson:gson`, `com.github.Ares-XI:byteops-api-modify` (premain-jar уже несёт `io.byteops.shadow.asm/gson/jetbrains` и `io.byteops.modify.*` внутри, а его POM из-за `createDependencyReducedPom=false` всё ещё тянет их транзитивно); свои: `gson:2.10.1` (compile), `dev.gradleplugins:gradle-api:8.11.1` (provided), `org.junit.jupiter:junit-jupiter:5.10.0` (test); shade 3.5.3: `minimizeJar=false`, `ManifestResourceTransformer` (`Main-Class = io.byteops.sourcebuilder.StubGeneratorCli`), `ServicesResourceTransformer`, фильтр `MANIFEST.MF`/`module-info.class`/подписей; **dependency-reduced-pom включён** (в `mavenLocal` уходит POM только с `gradle-api` provided → потребитель не тянет нерелоцированный ASM; `modules/byteops-stubs-generator/dependency-reduced-pom.xml` в `.gitignore`); `maven.compiler.source/target` = 21; surefire 3.2.5 (`useModulePath=false`), resources-plugin UTF-8.
- [x] **1.2** `src/main/resources/META-INF/gradle-plugins/io.byteops.sourcebuilder.properties`: `implementation-class=io.byteops.sourcebuilder.StubsGeneratorPlugin`.
- [x] **1.3** `StabsGeneratorPlugin`/`StabsGeneratorMain` удалены; заглушки (`byteopsSources`, `:sources`-classifier, подмена `com.example` → `io.byteops:*-modified`, зависимость `io.byteops:byteops-stubs-generaror`) убраны; DSL-расширение вынесено в `ByteOpsExtension`.
- [x] **1.4** Каркас CLI: `StubGeneratorCli.main` → `System.exit(StubGenerator.run(args))`; `StubGenerator` — оркестратор, возвращает код выхода (тестируется без `System.exit`), валидирует аргументы/пути, печатает их и временно возвращает `EXIT_NOT_IMPLEMENTED = 7` (до этапа 4); логирование — `StubGenerator.info/warn/err` с префиксом `[byteops-stubs]`.
  Аргументы: `<configFile> <classpathDir> <sourceDirs> <modifyClassesDir> <outputDir> [<projectClassesDir>]` (`sourceDirs` — через `File.pathSeparator`).
  Коды выхода: `0` ok · `1` неверные аргументы · `2` нет файла/каталога · `3` ошибка конфига · `4` ошибка компиляции modify-класса · `5` ошибка парсинга `@Modify`-класса · `6` I/O · `7` «не реализовано» (временно).
  Вывод: префикс `[byteops-stubs]`, WARN для «source directory/project classes directory not found, ignoring» и (этап 4) «таргет/`unlock`-класс не найден в classpath».
- [x] **1.5** `StubsGeneratorPlugin` (Gradle API 8.11, Java 21): применяет `java`-плагин, если его нет; расширение `byteops { configName }` (convention `$byteops.json`, без `.json` — дописываем, ищем в `main.resources.srcDirs`, иначе `IllegalStateException` с подсказкой); `byteopsClasspath` (`Sync`): `from(configurations.compileClasspath)` → `build/byteops/classpath`; `generateStubs` (`JavaExec`, group `byteops`): `mainClass = StubGeneratorCli`, `classpath = jar плагина (CodeSource) + files(build/byteops/classpath)`, `args` в `doFirst` (6 аргументов, `build/classes/java/main` передаётся всегда — CLI игнорирует отсутствующий), `dependsOn(byteopsClasspath)`, `inputs` = config + `sourceSets.main.java` (classpath-dir уже `@Classpath` JavaExec), `outputs` = `build/byteops/stubs`; `afterEvaluate`: `sourceSets.main.compileClasspath` и `compileJava.setClasspath` → `files(byteops-stubs.jar)`; для `test` — `files(стаб, main.output, configurations.testCompileClasspath)` и `compileTestJava.setClasspath`; `runtimeClasspath` не трогаем.
- [x] **1.6** Задача не подключена к жизненному циклу: на чистом проекте без стабов `compileJava` падает с «cannot find symbol» — это ожидаемо, в README пишем «сначала `./gradlew generateStubs`».

**Проверка (выполнено):** `mvn -B -pl modules/byteops-stubs-generator -am clean install -DskipTests` → BUILD SUCCESS; в `target/byteops-stubs-generator-1.0.0.jar` (809 записей): `io/byteops/sourcebuilder/*` (+`ByteOpsExtension`), `io/byteops/shadow/asm/*` (117 классов), `com/google/gson/*` (217), `META-INF/gradle-plugins/io.byteops.sourcebuilder.properties`, `Main-Class: io.byteops.sourcebuilder.StubGeneratorCli`; нет `org/objectweb/*`, `module-info`, `META-INF/versions/**`; установленный POM — только `gradle-api` (provided) + `junit-jupiter` (test). CLI-каркас: без аргументов → код 1 + usage, отсутствующий конфиг → код 2, валидные пути → код 7 + эхо аргументов. **Остаётся владельцу локально:** `./gradlew tasks --group byteops` (видит `byteopsClasspath` и `generateStubs`) и `./gradlew generateStubs` (доходит до CLI-каркаса).

### Этап 2 — компилятор modify-классов — [x] выполнено 31.12.2026
- [x] **2.1** `instrumentation/ByteOpsConfigParser`: gson, UTF-8, `InternalBootManager` убран; `parse(File) -> ModifyConfigFormat` кидает `StubGenerationException(EXIT_CONFIG)` (нет файла / пустой файл / битый json с текстом gson / пустая строка в `modify`/`unlock`); списки нормализуются (trim, без пустых и дубликатов, порядок конфига сохраняется); `classpath` всегда пустой (генератор его не читает).
- [x] **2.2** `instrumentation/ModifyClassCompiler.compile(List<String> modifyClasses, Path classpathDir, List<File> sourceDirs, Path modifyClassesDir, Path projectClassesDir) -> Map<String, byte[]>` (LinkedHashMap, порядок конфига): чистит/создаёт `modifyClassesDir`, компилирует найденные исходники через `ToolProvider.getSystemJavaCompiler()` (null → сообщение «run with a JDK» → код 4), `StandardJavaFileManager`, опции `-classpath` (jar'ы `classpathDir` по имени + `projectClassesDir`, если каталог есть), `-sourcepath` (`sourceDirs`), `-d modifyClassesDir`, `-proc:none`, `-nowarn`, `-encoding UTF-8`; `DiagnosticCollector` печатает в stderr как `path:line: error: ...`; ошибки → `StubGenerationException(EXIT_COMPILE)` (код 4).
- [x] **2.3** Поиск исходника по FQN (`a.b.C` → `<srcDir>/a/b/C.java`); не найден → байты берутся из `<fqn>.class` в jar'ах `classpathDir` (лог «using precompiled @Modify class … from <jar>»); нет нигде → код 4 с перечислением, где искали. Сопутствующее: `StubGenerationException(exitCode, message, cause)`; `ByteOpsJarManager.jars(Path)` (только `*.jar`, сортировка по имени; WIP-заглушка `getFiles(String)` удалена); `StubGenerator.run` склеил шаги 1–2 (конфиг → компиляция → лог `modify/unlock classes`, `modify bytecode`) и ловит `StubGenerationException` → печать + код; после компиляции по-прежнему `EXIT_NOT_IMPLEMENTED = 7`.

**Проверка (выполнено):** `mvn -B -pl modules/byteops-stubs-generator clean install -DskipTests` → BUILD SUCCESS. Прогон CLI (`-cp "target/byteops-stubs-generator-1.0.0.jar;<classpathDir>\*"`, в `classpathDir`: `paper-api-1.21.7-R0.1-SNAPSHOT.jar`, `annotations-26.0.2.jar`, `byteops-api-modify-1.0.0.jar`) на `modules/GammaX-test-modify/src/main/java` + `gamma.json`: `VectorModify` скомпилирован (2763 байта, `modify-classes/ru/dark/gammaXTestModify/modifies/VectorModify.class`), попутно неявно скомпилирован `VectorAccessor` (безвредно), код 7. Fallback: `io.byteops.modify.Modify` взят из `byteops-api-modify-1.0.0.jar` (456 байт), порядок конфига сохранён. Ошибки: нет исходника и класса → код 4; ошибка типов в modify-классе → код 4 + `BrokenModify.java:5: error: incompatible types: java.lang.String cannot be converted to int`; битый json → код 3 (`EOFException at line 2 column 1 path $.modify[0]`); пустая строка в `modify` → код 3; пустой файл → код 3; нет файла конфига → код 2. Вариант с 5 аргументами (без `projectClassesDir`) тоже работает.

### Этап 3 — реестр modify-классов — [x] выполнено 31.12.2026
- [x] **3.1** `instrumentation/ModifyClassRegistry`: `ModifyClassRegistry.build(Map<fqn, byte[]> modifyClasses, List<String> unlock, AsmClassParser parser)` — `ClassInfoReader.read(bytes)` + `ModifyClassBuilder(parser, errors::add).build(info, null)` (тот же путь, что `premainapi.AsmClassParser.parse`, но парсер — свой, см. ниже); ошибки собираются в сообщение `failed to parse @Modify class <binaryName>\n - <err>…` и кидаются как `StubGenerationException(EXIT_PARSE)` (код 5); `target == null` тоже код 5.
  **Отступление от решения по парсингу:** `premainapi.AsmClassParser.parse(byte[])` резолвит классы только через системный загрузчик (`ClassBytes.read`), поэтому интерфейс modify-класса из самого проекта (`ru.dark.gammaXTestModify.VectorAccessor`) не находится (и CLI требовал бы все зависимости в `-cp`). Введён `instrumentation/ClasspathClassParser extends io.byteops.internal.instrumentation.AsmClassParser`: резолв `modifyClassesDir` → `projectClassesDir` → jar'ы `classpathDir` (`ByteOpsJarManager.findClass`), кэш `ClassInfo` + `missing`. Следствие: `ModifyValidator`/`InterfaceImplementation` берут `AsmClassParser.getInstance()` (в генераторе null → резолвер `name -> null`), т.е. валидация идёт только по объявленным в таргете членам — как и предполагалось при работе без агента. *(Уточнено на этапе 4: `ClasspathClassParser.install()` заполняет `AsmClassParser.instance`, поэтому валидация снова видит иерархию таргета из jar'ов `classpathDir`.)*
- [x] **3.2** `Map<String /*internal target*/, List<ModifyClass>>` (`LinkedHashMap`, порядок конфига; несколько бандлов на один таргет — список; `bundles()/bundlesFor(internal)`/`bundleCount()`/`isTarget`) и `Set<String> unlock` (`LinkedHashSet`, `isUnlocked`) через `instrumentation/UnlockedClasses.normalize`: `a.b.C` → `a/b/C`, `Outer.Inner` → `Outer$Inner` (первый сегмент с заглавной буквы начинает класс), готовый internal (`a/b/C`) — как есть, без заглавных сегментов — последний сегмент считается классом (`com.example.foo` → `com/example/foo`), trim.
  Сопутствующее: `ByteOpsJarManager.findClass(List<Path>, internalName) -> JarClass(jar, bytes)` (общий поиск класса в jar'ах; `ModifyClassCompiler.readClassFromJars` переведён на него); `StubGenerator.run` строит `ClasspathClassParser` + реестр, логирует `target = <binary> <- [bundle…]`, `unlock internal = [...]`, `registry = N target(s), M bundle(s), K unlock(s)`; после этапа 3 по-прежнему `EXIT_NOT_IMPLEMENTED = 7`.

**Проверка (выполнено):** `mvn -B -pl modules/byteops-stubs-generator clean install -DskipTests` → BUILD SUCCESS. CLI с **минимальным** `-cp` (`target/byteops-stubs-generator-1.0.0.jar`, без зависимостей и без `classpathDir\*`), `classpathDir` = paper-api-1.21.7 + annotations-26.0.2 + byteops-api-modify-1.0.0, источники `GammaX-test-modify/src/main/java` + `gamma.json`: `target = org.bukkit.util.Vector <- [ru.dark.gammaXTestModify.modifies.VectorModify]`, `registry = 1 target(s), 1 bundle(s), 0 unlock(s)`, код 7 (таргет и `VectorAccessor` найдены без системного загрузчика). `unlock`-нормализация: `[io.byteops.internal.format.functional.inject.LocalSlots, "  org.bukkit.util.Vector.Inner  ", "a/b/C", "com.example.foo"]` → `[io/byteops/internal/format/functional/inject/LocalSlots, org/bukkit/util/Vector$Inner, a/b/C, com/example/foo]`. Ошибки: обычный класс в `modify` → код 5 + `failed to parse @Modify class com.example.NotAModify` / ` - @Modify class must be abstract`; таргет не найден (precompiled `VectorModify` из `GammaX-test-modify-1.0.0.jar`, paper-api убран из `classpathDir`) → код 5 + ` - class bytecode not found for @Modify target: org.bukkit.util.Vector`.

### Этап 4 — трансформация и запись стаба — [x] выполнено 31.12.2026
- [x] **4.1** `ByteOpsJarManager`: `jars(Path)` (только `*.jar`, сортировка по имени), `isServiceEntry(String)` (`META-INF/MANIFEST.MF` без учёта регистра, `META-INF/*.SF|*.DSA|*.RSA`, `module-info.class` / `*/module-info.class`, `META-INF/versions/**`), `forEachEntry(List<Path>, EntryVisitor)` — обход записей всех jar'ов в порядке списка, каталоги пропускаются, дедупликация по имени записи (`HashSet`, «первый выигрывает»), байты записи читаются в колбэк `visit(name, bytes)`; ошибки jar'а → `EXIT_IO`.
- [x] **4.2** `ByteOpsClassTransformer`:
  - `applyBundles(byte[] bytes, List<ModifyClass> bundles)` — по бандлу `AsmClassModify.modify(bytes, bundle)` в порядке конфига; исключение бандла → `StubGenerator.warn("failed to apply @Modify class …, all changes of this bundle were rolled back: …")` и откат к байтам до бандла (остальные бандлы продолжают применяться);
  - `unlock(byte[] bytes)` — `MarkerModifier` с `MarkerTarget.ofClass(new MarkerFlags(ACC_PUBLIC, ACC_PRIVATE | ACC_PROTECTED))` (`ACC_*` — свои `int`, `org.objectweb.asm` не используется; `InnerClasses`-запись правит сам `MarkerModifier`);
  - порядок для класса, который и таргет, и `unlock`: сначала бандлы, потом `unlock` (в `StubGenerator.transformEntry`).
- [x] **4.3** `StubsJarWriter`: чистит `outputDir` (рекурсивно, каталог создаётся заново), пишет `byteops-stubs.jar` (`JarOutputStream`), манифест минимальный (`Manifest-Version: 1.0\r\n\r\n`) — пишется своим entry, а не через `JarOutputStream(out, manifest)`, чтобы у него тоже было фиксированное время; `setTime(0)` у всех записей; `entryCount()` без манифеста; ошибки → `EXIT_IO`.
- [x] **4.4** `StubGenerator`: `GeneratorClassLoader.install` + `ClasspathClassParser.install()` → сборка реестра → `jars` → `forEachEntry` с `transformEntry` (ресурсы копируются как есть, `.class`: бандлы → `unlock`) → WARN `target class not found in classpath: …` / `unlock class not found in classpath: …` → сводка `stubs jar / stubs entries = N (C classes, R resources) / transformed = T class(es) from K target(s) / unlocked = U class(es) / warnings = W`; `warnings` — счётчик в `StubGenerator` (`warn()` инкрементит, `warnings()` читает, сбрасывается в начале `run`); код `EXIT_NOT_IMPLEMENTED = 7` удалён, успешный прогон возвращает `0`.
  **Мост к premain-интерналиям (новое, 31.12.2026):** `AsmClassModify.modify` для `@Extend`-полей/методов, `@Constructor` и `@Inject` читает байткод самого modify-класса через `ClassBytes.read` → `JarClassLoader.getInstance()`, а `ModifyValidator`/`InterfaceImplementation` резолвят через `AsmClassParser.getInstance()`; в генераторе агент не стартует, поэтому оба статических слота заполняются рефлексией (сеттеры premain принимают только классы из `io.byteops.shadow`): `instrumentation/GeneratorClassLoader extends JarClassLoader` (`byteCache` = байты скомпилированных modify-классов + все `.class` из `modifyClassesDir`: внутренние/анонимные классы, лямбды, неявно скомпилированные исходники проекта) и `ClasspathClassParser.install()` (`AsmClassParser.instance`). Следствие: валидация `@Provide`/`@Extend` снова видит иерархию таргета из jar'ов `classpathDir`, как рантайм (уточнение к примечанию этапа 3.1). `ClassBytes.read` для классов вне `modifyClassesDir` (например, JDK) по-прежнему возвращает `null`.

**Проверка (выполнено):** `mvn -B -pl modules/byteops-stubs-generator clean install -DskipTests` → BUILD SUCCESS. CLI (`-cp target/byteops-stubs-generator-1.0.0.jar`, `classpathDir` = paper-api-1.21.7 + annotations-26.0.2 + byteops-api-modify-1.0.0) на `GammaX-test-modify` + `gamma.json`: `jars = 3`, `stubs entries = 2272 (2268 classes, 4 resources)`, `transformed = 1 class(es) from 1 target(s)`, `warnings = 0`, код 0, ~1.2 с, `byteops-stubs.jar` ≈ 2.8 МБ. `javap -p -cp byteops-stubs.jar org.bukkit.util.Vector`: `implements …,ru.dark.gammaXTestModify.VectorAccessor`, `public double x/y/z` (были `protected`), `public double myCustomValue_903e8i2193u20193u02918$<uuid>`, `private final String name_903e8i2193u20193u02918$<uuid>`, `public getName_…/getMyCustomValue_…/setMyCustomValue_…/myInvoke_…`, `public Vector(String)`. Компиляция примера (`new Vector("a")`, `v.x`, `v.getMyCustomValue_…()`, `setMyCustomValue_…`, `myInvoke_…`, `v.y/z`) через `javac -cp byteops-stubs.jar` без кастов — код 0. `unlock`-сценарий (`cp` + `byteops-api-premain-1.0.0.jar`, `unlock = [LocalSlots, com.example.Missing]`): `LocalSlots` → `public final class`, WARN `unlock class not found in classpath: com.example.Missing`, `unlocked = 1`, `warnings = 1`, код 0. Откат бандла: второй `@Modify`-класс с тем же `@Extend public String getName_…` → WARN `failed to apply @Modify class com.example.DuplicateModify, all changes of this bundle were rolled back: … method already exists in target: getName_903e8i2193u20193u02918()Ljava/lang/String;`, изменения первого бандла сохранены, код 0. **Наблюдение:** jar не побайтно воспроизводим между прогонами — `ExtendField` (premain) генерирует суффикс имени `@Extend`-поля через `UUID.randomUUID()`, т.е. содержимое класса меняется от запуска к запуску (время/порядок записей в jar фиксированы); рантайм не трогаем.

### Этап 5 — проверка на `GammaX-test-modify` (CLI — здесь, Gradle — локально у владельца)
- [ ] **5.1** `mvn -B clean install -DskipTests` (весь реактор) → собрать `classpathDir`: `paper-api-1.21.7-R0.1-SNAPSHOT.jar` + транзитивы + `byteops-api-modify-1.0.0.jar`.
- [ ] **5.2** Ручной прогон CLI (без Gradle-демона, он в окружении агента не поднимается):
  `java -cp "modules/byteops-stubs-generator/target/byteops-stubs-generator-1.0.0.jar" io.byteops.sourcebuilder.StubGeneratorCli <gamma.json> <classpathDir> <src/main/java> <tmp/modify-classes> <tmp/stubs>`
  (зависимости в `-cp` CLI больше не нужны: с этапа 3 таргет/интерфейсы резолвит `ClasspathClassParser` из `modifyClassesDir`/`projectClassesDir`/jar'ов `classpathDir`; `classpathDir\*` в `-cp` безвреден).
- [ ] **5.3** Проверки результата: `javap -p -cp out/byteops-stubs.jar org.bukkit.util.Vector` — есть `public double myCustomValue_903e8i2193u20193u02918`, `getName_...`, `getMyCustomValue_...`, `setMyCustomValue_...`, `myInvoke_...`, конструктор `Vector(String)`; компиляция примера из `about_byteops-stubs-generator.md` (`new Vector("a")`, `test.x`, `test.getMyCustomValue_...()`) против стаба без кастов.
- [ ] **5.4** Сценарий `unlock`: конфиг с `"unlock": ["io.byteops.internal.format.functional.inject.LocalSlots"]` + `byteops-api-premain-1.0.0.jar` в `classpathDir` → `javap` показывает `public final class LocalSlots`.
- [ ] **5.5** Gradle-часть (`./gradlew generateStubs` + компиляция проекта против стаба) — проверяет владелец локально (в окружении агента Gradle-демон недоступен).

### Этап 6 — тесты и README
- [ ] **6.1** JUnit 5:
  - `ByteOpsConfigParserTest` — валидный конфиг, пустые списки, битый JSON, отсутствующий файл;
  - `ByteOpsJarManagerTest` — список jar'ов (сортировка, не-jar игнор), фильтр служебных записей;
  - `ByteOpsClassTransformerTest` — фикстуры компилируются в тесте через `JavaCompiler`: `@Visible` на классе, `@Provide @Visible` поле, `@Extend` поле/метод, `@Constructor`, `unlock` package-private класса (и вложенного), откат бандла при ошибке второго `@Modify`-класса;
  - `StubGeneratorCliTest` (end-to-end) — tmp-каталоги, фикстурный jar, запуск `StubGenerator.run(...)`, проверка кода возврата и содержимого `byteops-stubs.jar` через `URLClassLoader` + рефлексию (без ASM).
- [ ] **6.2** `modules/byteops-stubs-generator/README.md` (по-английски, как README остальных модулей): подключение (mavenLocal + `buildscript`/`plugins`), `byteops { configName }`, `./gradlew generateStubs`, артефакты `build/byteops/*`, ограничения.

---

## 5. Ограничения и риски (фиксируем в README)

- **Таргеты — только из зависимостей.** Классы самого проекта в стаб-jar не попадают (`@Modify` над собственным классом проекта стабов не даст).
- **Modify-классы — в `src/main/java` проекта** (или уже скомпилированные в classpath). Если modify-класс ссылается на классы проекта, которым самим нужны стабы, — компиляция modify-класса упадёт (fail fast).
- **Merged jar:** выбрасываются `module-info.class`, `META-INF/versions/**`, подписи; дубликаты записей — «первый выигрывает». Для компиляции этого достаточно; если понадобится multi-release — вернуться к per-dependency jar'ам.
- **`@Extend`-метод с лямбдой/анонимным классом** может ссылаться на `ModifyClass$1` — для компиляции не важно (тела не резолвятся), в рантайме классы modify-класса есть в jar плагина пользователя.
- **Порядок jar'ов** — по имени файла; при конфликте классов между jar'ами побеждает первый (как обычно на classpath).
- **ASM:** в генераторе не используем `org.objectweb.asm` (только релоцированные `io.byteops.shadow.asm` внутри premain-jar) — чтобы не конфликтовать с ASM Gradle-демона.
- **Gradle-демон в окружении агента не запускается** (клиент не подключается к форк-демону) — Gradle-обвязку гоним локально у владельца, CLI-часть валидируем здесь.
- **Мост к premain-интерналиям через рефлексию:** `JarClassLoader.instance` и `AsmClassParser.instance` — приватные статические поля premain-классов (их `setInstance` принимает только классы `io.byteops.shadow`). Если в premain их переименуют/уберут — генератор упадёт с `EXIT_IO` и текстом `failed to install the generator class loader` / `failed to install the class parser`.
- **Jar не побайтно воспроизводим:** время и порядок записей фиксированы, но `ExtendField` (premain) даёт `@Extend`-полю случайный суффикс `$<uuid>` (`UUID.randomUUID()`), поэтому содержимое трансформированного класса меняется между запусками.

---

## 6. Вне объёма этого плана

- Рантайм (`byteops-api-premain`, `byteops-api-modify`) — не меняем; `ModifyConfigFormat.unlock` и `classpath` уже есть (WIP владельца).
- Деплой в `mavenLocal`/JitPack, правки `jitpack.yml`, README корня, устаревшие ссылки на `byteops-api-boot`, `GammaX-test-modify` (Maven) — отдельно.
- Замена `javax.tools`-компиляции на парсинг исходников и per-dependency jar'ы — только если merged jar окажется недостаточно.

---

## 7. Порядок работ (по приоритетам от 30.12.2026)

1. **Этап 1** — настройка плагина: `pom.xml`/дескриптор/переименования + каркас CLI + `StubsGeneratorPlugin` (`byteopsClasspath`, `generateStubs`, подмена `compileClasspath`) — **[x] готово 30.12.2026**.
2. **Этап 2** — компилятор modify-классов: `ByteOpsConfigParser` + `ModifyClassCompiler` (`javax.tools`) — **[x] готово 31.12.2026**.
3. **Этап 3** — реестр `ModifyClass` (`ModifyClassRegistry` + `UnlockedClasses`) — **[x] готово 31.12.2026**; **Этап 4** — трансформация (`AsmClassModify` + `unlock`), запись `byteops-stubs.jar`, мост `GeneratorClassLoader`/`ClasspathClassParser.install()` — **[x] готово 31.12.2026**.
4. **Этап 5** — проверка CLI на `GammaX-test-modify` (5.1–5.4 здесь, 5.5 — локально у владельца).
5. **Этап 6** — тесты и README → финальный `mvn -B clean verify`.




