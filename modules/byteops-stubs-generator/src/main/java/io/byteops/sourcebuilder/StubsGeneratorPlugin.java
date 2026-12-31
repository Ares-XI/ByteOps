package io.byteops.sourcebuilder;

import org.gradle.api.Plugin;
import org.gradle.api.Project;
import org.gradle.api.artifacts.Configuration;
import org.gradle.api.file.Directory;
import org.gradle.api.file.FileCollection;
import org.gradle.api.plugins.JavaPlugin;
import org.gradle.api.provider.Provider;
import org.gradle.api.tasks.JavaExec;
import org.gradle.api.tasks.SourceSet;
import org.gradle.api.tasks.SourceSetContainer;
import org.gradle.api.tasks.Sync;
import org.gradle.api.tasks.TaskProvider;
import org.gradle.api.tasks.compile.JavaCompile;

import io.byteops.sourcebuilder.instrumentation.StubsJarWriter;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.CodeSource;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

public class StubsGeneratorPlugin implements Plugin<Project> {
    public static final String PLUGIN_ID = "io.byteops.sourcebuilder";
    public static final String EXTENSION_NAME = "byteops";
    public static final String TASK_GROUP = "byteops";
    public static final String DEFAULT_CONFIG_NAME = "$byteops.json";
    public static final String STUBS_JAR_NAME = StubsJarWriter.FILE_NAME;

    public static final String CLASSPATH_TASK_NAME = "byteopsClasspath";
    public static final String GENERATE_TASK_NAME = "generateStubs";
    public static final String STUBS_CONFIGURATION_NAME = "byteopsStubs";

    private static final String MAIN_CLASS = "io.byteops.sourcebuilder.StubGeneratorCli";

    @Override
    public void apply(Project project) {
        project.getPlugins().apply("java");

        ByteOpsExtension extension = project.getExtensions().create(EXTENSION_NAME, ByteOpsExtension.class);
        extension.getConfigName().convention(DEFAULT_CONFIG_NAME);

        SourceSetContainer sourceSets = project.getExtensions().getByType(SourceSetContainer.class);
        SourceSet main = sourceSets.getByName(SourceSet.MAIN_SOURCE_SET_NAME);

        // Gradle 9 refuses dependencies declared directly on the resolvable compileClasspath
        // configuration ("Dependencies can not be declared against the `compileClasspath`
        // configuration"), so the stubs module sits in its own declarable configuration that both
        // compile classpaths extend.
        //
        // The stubs jar is published into a local flatDir repository and consumed as the module
        // io.byteops:byteops-stubs:1.0.0 instead of being a plain files(...) entry. IntelliJ builds
        // its module libraries from Gradle dependencies (a bare files(...) entry of
        // SourceSet.compileClasspath stays invisible there) and keeps a file dependency last in the
        // list, so a bare jar file would lose against the original library and the IDE would keep
        // showing the untransformed class. A module dependency is matched to its file and keeps the
        // position that file has on the compile classpath, which is the first one.
        project.getRepositories().flatDir(repository -> repository.dirs(
                project.getLayout().getBuildDirectory().dir("byteops/stubs")));
        Configuration stubsConfiguration = project.getConfigurations().create(STUBS_CONFIGURATION_NAME, configuration -> {
            configuration.setDescription("ByteOps generated stubs (" + STUBS_JAR_NAME
                    + "), part of the compile classpaths");
            configuration.setCanBeResolved(false);
            configuration.setCanBeConsumed(false);
            configuration.setCanBeDeclared(true);
        });
        project.getDependencies().add(stubsConfiguration.getName(), StubsJarWriter.MODULE_NOTATION);
        extendCompileClasspath(project, JavaPlugin.COMPILE_CLASSPATH_CONFIGURATION_NAME, stubsConfiguration);
        extendCompileClasspath(project, JavaPlugin.TEST_COMPILE_CLASSPATH_CONFIGURATION_NAME, stubsConfiguration);

        Provider<Directory> classpathDir = project.getLayout().getBuildDirectory().dir("byteops/classpath");
        Provider<Directory> modifyClassesDir = project.getLayout().getBuildDirectory().dir("byteops/modify-classes");
        Provider<Directory> stubsDir = project.getLayout().getBuildDirectory().dir("byteops/stubs");
        Provider<Directory> projectClassesDir = project.getLayout().getBuildDirectory().dir("classes/java/main");

        TaskProvider<Sync> classpathTask = project.getTasks().register(CLASSPATH_TASK_NAME, Sync.class, task -> {
            task.setGroup(TASK_GROUP);
            task.setDescription("Copies the compile classpath jars of the project into build/byteops/classpath");
            // The stubs jar is part of compileClasspath (through the byteopsStubs configuration, see
            // apply()), so it has to be kept out of the generator input: the generator would scan
            // its own previous output and transform the already transformed classes again.
            task.from(project.getConfigurations().getByName("compileClasspath"));
            task.exclude(StubsJarWriter.FILE_PREFIX + "*.jar");
            task.exclude("**/" + StubsJarWriter.FILE_PREFIX + "*.jar");
            task.into(classpathDir);
        });

        project.getTasks().register(GENERATE_TASK_NAME, JavaExec.class, task -> {
            task.setGroup(TASK_GROUP);
            task.setDescription("Generates compile-time stubs (build/byteops/stubs/" + STUBS_JAR_NAME
                    + ") from the ByteOps config; run it before compiling");
            task.dependsOn(classpathTask);
            task.getMainClass().set(MAIN_CLASS);
            task.setClasspath(project.files(pluginLocation(), classpathDir));

            // Everything the task needs is resolved here, at configuration time: the configuration
            // cache cannot serialize a SourceSet or the project-bound providers, so neither a
            // doFirst action nor a lazy provider is stored in the task state.
            File config = resolveConfigFile(project, extension.getConfigName().get());
            List<File> sourceDirs = new ArrayList<>(main.getJava().getSrcDirs());
            sourceDirs.sort(Comparator.naturalOrder());
            task.setArgs(Arrays.asList(
                    config.getAbsolutePath(),
                    classpathDir.get().getAsFile().getAbsolutePath(),
                    joinPaths(sourceDirs),
                    modifyClassesDir.get().getAsFile().getAbsolutePath(),
                    stubsDir.get().getAsFile().getAbsolutePath(),
                    projectClassesDir.get().getAsFile().getAbsolutePath()));

            task.getInputs().file(config).withPropertyName("byteopsConfig");
            task.getInputs().files(project.files(sourceDirs)).withPropertyName("byteopsSources");
            task.getOutputs().dir(stubsDir).withPropertyName("byteopsStubs");
        });

        project.afterEvaluate(StubsGeneratorPlugin::prepareProject);
    }

    /**
     * Finishes the project setup once the build script has been evaluated.
     *
     * <p>The stubs jar must exist before anything resolves the compile classpath: the module
     * {@code io.byteops:byteops-stubs:1.0.0} is resolved from the local flatDir repository during
     * the configuration phase (by the IDE, by {@code gradle dependencies}, by the compile classpath
     * itself) and a missing file fails the resolution. An empty jar stands in until
     * {@code generateStubs} replaces it.
     */
    private static void prepareProject(Project project) {
        ensureStubsJar(project);
        replaceCompileClasspaths(project);
    }

    private static void ensureStubsJar(Project project) {
        File stubsJarFile = stubsJar(project);
        if (stubsJarFile.isFile()) {
            return;
        }
        File dir = stubsJarFile.getParentFile();
        try {
            Files.createDirectories(dir.toPath());
            try (OutputStream stream = Files.newOutputStream(stubsJarFile.toPath());
                 JarOutputStream out = new JarOutputStream(stream)) {
                JarEntry entry = new JarEntry("META-INF/MANIFEST.MF");
                entry.setTime(0L);
                out.putNextEntry(entry);
                out.write("Manifest-Version: 1.0\r\n\r\n".getBytes(StandardCharsets.UTF_8));
                out.closeEntry();
            }
        } catch (IOException e) {
            throw new IllegalStateException("Cannot create the stubs placeholder " + stubsJarFile, e);
        }
    }

    private static void replaceCompileClasspaths(Project project) {
        SourceSetContainer sourceSets = project.getExtensions().getByType(SourceSetContainer.class);
        SourceSet main = sourceSets.getByName(SourceSet.MAIN_SOURCE_SET_NAME);

        File stubsJarFile = stubsJar(project);
        // build/byteops/modify-classes holds the compiled @Modify classes and the accessor
        // interfaces they generate (VectorAccessor and friends); the transformed classes implement
        // those interfaces, so they have to be on the compile classpath as well.
        File modifyClassesDir = new File(stubsJarFile.getParentFile().getParentFile(), "modify-classes");
        FileCollection stubs = project.files(stubsJarFile, modifyClassesDir);

        // The stubs jar goes first so that the transformed classes win over the originals; the
        // original compile classpath stays behind it so that everything the stub does not contain
        // (it holds the transformed classes only) remains resolvable for the compiler. The stubs jar
        // is also a dependency of the compileClasspath configuration (module byteops-stubs), so the
        // file occurs twice here; FileCollection de-duplicates it and keeps the first position.
        FileCollection mainClasspath = stubs.plus(main.getCompileClasspath());
        main.setCompileClasspath(mainClasspath);
        project.getTasks().named(JavaPlugin.COMPILE_JAVA_TASK_NAME, JavaCompile.class, task -> {
            task.setClasspath(mainClasspath);
            task.dependsOn(GENERATE_TASK_NAME);
        });

        SourceSet test = sourceSets.findByName(SourceSet.TEST_SOURCE_SET_NAME);
        if (test == null) {
            return;
        }
        FileCollection testClasspath = stubs.plus(test.getCompileClasspath());
        test.setCompileClasspath(testClasspath);
        project.getTasks().named(JavaPlugin.COMPILE_TEST_JAVA_TASK_NAME, JavaCompile.class, task -> {
            task.setClasspath(testClasspath);
            task.dependsOn(GENERATE_TASK_NAME);
        });
    }

    private static void extendCompileClasspath(Project project, String configurationName,
                                               Configuration stubsConfiguration) {
        Configuration classpath = project.getConfigurations().findByName(configurationName);
        if (classpath == null) {
            return;
        }
        classpath.extendsFrom(stubsConfiguration);
    }

    private static File stubsJar(Project project) {
        File dir = project.getLayout().getBuildDirectory().dir("byteops/stubs").get().getAsFile();
        return new File(dir, STUBS_JAR_NAME);
    }

    private static String joinPaths(List<File> dirs) {
        StringBuilder builder = new StringBuilder();
        for (File dir : dirs) {
            if (builder.length() > 0) {
                builder.append(File.pathSeparator);
            }
            builder.append(dir.getAbsolutePath());
        }
        return builder.toString();
    }

    private static File resolveConfigFile(Project project, String configName) {
        String name = configName == null || configName.isEmpty() ? DEFAULT_CONFIG_NAME : configName;
        if (!name.endsWith(".json")) {
            name = name + ".json";
        }

        SourceSetContainer sourceSets = project.getExtensions().getByType(SourceSetContainer.class);
        SourceSet main = sourceSets.getByName(SourceSet.MAIN_SOURCE_SET_NAME);
        for (File dir : main.getResources().getSrcDirs()) {
            File candidate = new File(dir, name);
            if (candidate.isFile()) {
                return candidate.getAbsoluteFile();
            }
        }

        throw new IllegalStateException("ByteOps config '" + name + "' was not found in main resources "
                + main.getResources().getSrcDirs() + ". Put the file into src/main/resources or set "
                + "byteops { configName = \"...\" } in build.gradle.");
    }

    private static File pluginLocation() {
        CodeSource source = StubsGeneratorPlugin.class.getProtectionDomain().getCodeSource();
        if (source == null || source.getLocation() == null) {
            throw new IllegalStateException("Cannot locate the " + PLUGIN_ID + " jar (no code source)");
        }
        try {
            return new File(source.getLocation().toURI());
        } catch (URISyntaxException e) {
            throw new IllegalStateException("Cannot locate the " + PLUGIN_ID + " jar: " + source.getLocation(), e);
        }
    }
}
