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
| Парсинг/трансформация | `premainapi.AsmClassParser.parse(byte[])` + `premainapi.AsmClassModify.modify(byte[], ModifyClass)` (без `ShadowModifyTransformer`/`JarClassLoader` — они требуют инициализированного агента) |
| Формат исходников | не трогаем — стабы это байткод (jar), а не переписанные `.java` |
| Порядок этапов | 1 (плагин) → 2 (компилятор) → 3 → 4 → 5 (проверка) → 6 (тесты/README) |

---

## 4. Этапы

Легенда: `[ ]` не начато · `[~]` в работе · `[x]` готово · `[!]` заблокировано

### Этап 1 — настройка плагина (делаем первым)
- [ ] **1.1** `modules/byteops-stubs-generator/pom.xml`:
  - зависимости: `byteops-api-premain:1.0.0` (compile) **с исключениями** `org.ow2.asm:*`, `org.jetbrains:annotations`, `com.google.code.gson:gson` (premain-jar уже несёт `io.byteops.shadow.asm/gson/jetbrains` внутри, а его POM из-за `createDependencyReducedPom=false` всё ещё тянет их транзитивно);
  - свои: `com.google.code.gson:gson:2.10.1` (compile), `dev.gradleplugins:gradle-api:8.11.1` (provided), `org.junit.jupiter:junit-jupiter:5.10.0` (test), `maven-surefire-plugin:3.2.5`;
  - shade: `minimizeJar=false` (ASM/gson используются опосредованно), `mainClass = io.byteops.sourcebuilder.StubGeneratorCli`;
  - свойства `maven.compiler.source/target` = 21 (сейчас в pom рассинхрон: properties 25, compiler plugin 21).
- [ ] **1.2** `src/main/resources/META-INF/gradle-plugins/io.byteops.sourcebuilder.properties`: `implementation-class=io.byteops.sourcebuilder.StubsGeneratorPlugin`.
- [ ] **1.3** Переименования: `StabsGeneratorPlugin` → `StubsGeneratorPlugin`, `StabsGeneratorMain` → `StubGeneratorCli`; убрать из плагина заглушки (`byteopsSources`, `:sources`-classifier, dependency substitution `com.example` → `io.byteops:*-modified`, зависимость `io.byteops:byteops-stubs-generaror:1.0`).
- [ ] **1.4** Каркас CLI (нужен, чтобы `generateStubs` уже ссылался на существующий `mainClass`): `StubGeneratorCli` — разбор аргументов → `StubGenerator.run(...)` → `System.exit(code)`; `StubGenerator` — оркестратор, возвращает код выхода (тестируется без `System.exit`), пока только печатает аргументы и `«не реализовано»`.
  Аргументы: `<configFile> <classpathDir> <sourceDirs> <modifyClassesDir> <outputDir> [<projectClassesDir>]` (`sourceDirs` — через `File.pathSeparator`).
  Коды выхода: `0` ok · `1` неверные аргументы · `2` нет файла/каталога · `3` ошибка конфига · `4` ошибка компиляции modify-класса · `5` ошибка парсинга `@Modify`-класса · `6` I/O.
  Вывод: префикс `[byteops-stubs]`, WARN для «таргет/`unlock`-класс не найден в classpath».
- [ ] **1.5** `StubsGeneratorPlugin`:
  - расширение `byteops { configName }` (convention `$byteops.json`; без `.json` — дописываем; ищем в `main.resources.srcDirs`, иначе ошибка с подсказкой);
  - `byteopsClasspath` (`Sync`): `from(configurations.compileClasspath)` → `build/byteops/classpath`;
  - `generateStubs` (`JavaExec`, group `byteops`): `mainClass = StubGeneratorCli`, `classpath = jar плагина (StubsGeneratorPlugin.class.protectionDomain.codeSource.location) + files(build/byteops/classpath)`, аргументы по п. 1.4, `dependsOn(byteopsClasspath)`, `inputs` (config, `sourceSets.main.java`, classpath-dir) / `outputs` (`build/byteops/stubs`);
  - `afterEvaluate`: подмена `sourceSets.main.compileClasspath` и `compileJava.setClasspath(...)` на `files(byteops-stubs.jar)`; для `test` — `files(стаб) + main.output + configurations.testCompileClasspath` (и `compileTestJava.setClasspath(...)`); `runtimeClasspath` не трогаем.
- [ ] **1.6** Задача не подключается к жизненному циклу: на чистом проекте без стабов `compileJava` падает с «cannot find symbol» — это ожидаемо, в README пишем «сначала `./gradlew generateStubs`».

**Проверка:** `mvn -B -pl modules/byteops-stubs-generator -am install -DskipTests` → BUILD SUCCESS; в `target/byteops-stubs-generator-1.0.0.jar` есть `io/byteops/sourcebuilder/*`, `io/byteops/shadow/asm/*`, `META-INF/gradle-plugins/io.byteops.sourcebuilder.properties`; локально у владельца в тестовом Gradle-проекте `./gradlew tasks --group byteops` показывает `byteopsClasspath` и `generateStubs`, `./gradlew generateStubs` доходит до CLI-каркаса.

### Этап 2 — компилятор modify-классов (делаем вторым)
- [ ] **2.1** `instrumentation/ByteOpsConfigParser`: gson, UTF-8, ошибки в `System.err` (убрать `InternalBootManager.getInstance().getPrintStream()`), `parse(File) -> ModifyConfigFormat` (бросает исключение с понятным текстом; `classpath` из JSON не читаем).
- [ ] **2.2** `instrumentation/ModifyClassCompiler`: `ToolProvider.getSystemJavaCompiler()` (нет → ошибка «требуется JDK»), `StandardJavaFileManager`, опции `-classpath` (jar'ы из `classpathDir` + `projectClassesDir`), `-sourcepath` (`sourceDirs`), `-d modifyClassesDir`, `-proc:none`, `-nowarn`, `-encoding UTF-8`; `DiagnosticCollector` → печать в stderr; ошибки → код 4.
- [ ] **2.3** Поиск исходника по FQN (`a.b.C` → `<srcDir>/a/b/C.java`); если не найден — искать `<path>.class` в jar'ах `classpathDir` и использовать как есть; если нет нигде → ошибка.

### Этап 3 — реестр modify-классов
- [ ] **3.1** `instrumentation/ModifyClassRegistry`: `AsmClassParser.parse(bytes)` → `ModifyClass`; ошибки → печать + код 5.
- [ ] **3.2** `Map<String /*internal target*/, List<ModifyClass>>` (порядок конфига) и `Set<String> unlock` (`UnlockedClasses.normalize`: `Outer.Inner` → `Outer$Inner`, `a.b.C` → `a/b/C`).

### Этап 4 — трансформация и запись стаба
- [ ] **4.1** `instrumentation/ByteOpsJarManager`: `List<Path> jars(Path dir)` (только `*.jar`, сортировка по имени), обход записей, фильтр служебных (`META-INF/MANIFEST.MF`, `META-INF/*.SF|*.DSA|*.RSA`, `module-info.class`, `META-INF/versions/**`), дедупликация по имени записи.
- [ ] **4.2** `instrumentation/ByteOpsClassTransformer`:
  - `byte[] applyBundles(byte[] bytes, List<ModifyClass> bundles)`: по бандлу `AsmClassModify.modify`, при исключении — WARN и откат к байтам до бандла (остальные бандлы продолжают применяться);
  - `byte[] unlock(byte[] bytes)`: `MarkerModifier` с `MarkerTarget.ofClass(new MarkerFlags(ACC_PUBLIC, ACC_PRIVATE | ACC_PROTECTED))` (константы — свои `int`, без зависимости на `org.objectweb.asm`, чтобы не тащить нерелоцированный ASM в classpath Gradle-демона);
  - порядок для класса, который и таргет, и `unlock`: сначала бандлы, потом `unlock`.
- [ ] **4.3** `instrumentation/StubsJarWriter`: `JarOutputStream` → `<outputDir>/byteops-stubs.jar`, минимальный манифест (`Manifest-Version: 1.0`), фиксированное время записей (`setTime(0)`), очистка `outputDir` перед записью, сводка в лог.
- [ ] **4.4** `StubGenerator`: склейка этапов 2–4, WARN по ненайденным таргетам/`unlock`-классам.

### Этап 5 — проверка на `GammaX-test-modify` (CLI — здесь, Gradle — локально у владельца)
- [ ] **5.1** `mvn -B clean install -DskipTests` (весь реактор) → собрать `classpathDir`: `paper-api-1.21.7-R0.1-SNAPSHOT.jar` + транзитивы + `byteops-api-modify-1.0.0.jar`.
- [ ] **5.2** Ручной прогон CLI (без Gradle-демона, он в окружении агента не поднимается):
  `java -cp "modules/byteops-stubs-generator/target/byteops-stubs-generator-1.0.0.jar;<classpathDir>\*" io.byteops.sourcebuilder.StubGeneratorCli <gamma.json> <classpathDir> <src/main/java> <tmp/modify-classes> <tmp/stubs>`
  (зависимости обязаны быть в `-cp` CLI: `ClassBytes.read` резолвит таргеты через системный загрузчик).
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

---

## 6. Вне объёма этого плана

- Рантайм (`byteops-api-premain`, `byteops-api-modify`) — не меняем; `ModifyConfigFormat.unlock` и `classpath` уже есть (WIP владельца).
- Деплой в `mavenLocal`/JitPack, правки `jitpack.yml`, README корня, устаревшие ссылки на `byteops-api-boot`, `GammaX-test-modify` (Maven) — отдельно.
- Замена `javax.tools`-компиляции на парсинг исходников и per-dependency jar'ы — только если merged jar окажется недостаточно.

---

## 7. Порядок работ (по приоритетам от 30.12.2026)

1. **Этап 1** — настройка плагина: `pom.xml`/дескриптор/переименования + каркас CLI + `StubsGeneratorPlugin` (`byteopsClasspath`, `generateStubs`, подмена `compileClasspath`).
2. **Этап 2** — компилятор modify-классов: `ByteOpsConfigParser` + `ModifyClassCompiler` (`javax.tools`).
3. **Этап 3 → Этап 4** — реестр `ModifyClass`, трансформация (`AsmClassModify` + `unlock`), запись `byteops-stubs.jar`.
4. **Этап 5** — проверка CLI на `GammaX-test-modify` (5.1–5.4 здесь, 5.5 — локально у владельца).
5. **Этап 6** — тесты и README → финальный `mvn -B clean verify`.




