package io.byteops.sourcebuilder;

import org.gradle.api.Plugin;
import org.gradle.api.Project;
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

import java.io.File;
import java.net.URISyntaxException;
import java.security.CodeSource;
import java.util.ArrayList;
import java.util.List;

public class StubsGeneratorPlugin implements Plugin<Project> {
    public static final String PLUGIN_ID = "io.byteops.sourcebuilder";
    public static final String EXTENSION_NAME = "byteops";
    public static final String TASK_GROUP = "byteops";
    public static final String DEFAULT_CONFIG_NAME = "$byteops.json";
    public static final String STUBS_JAR_NAME = "byteops-stubs.jar";

    public static final String CLASSPATH_TASK_NAME = "byteopsClasspath";
    public static final String GENERATE_TASK_NAME = "generateStubs";

    private static final String MAIN_CLASS = "io.byteops.sourcebuilder.StubGeneratorCli";

    @Override
    public void apply(Project project) {
        project.getPlugins().apply("java");

        ByteOpsExtension extension = project.getExtensions().create(EXTENSION_NAME, ByteOpsExtension.class);
        extension.getConfigName().convention(DEFAULT_CONFIG_NAME);

        SourceSetContainer sourceSets = project.getExtensions().getByType(SourceSetContainer.class);
        SourceSet main = sourceSets.getByName(SourceSet.MAIN_SOURCE_SET_NAME);

        Provider<Directory> classpathDir = project.getLayout().getBuildDirectory().dir("byteops/classpath");
        Provider<Directory> modifyClassesDir = project.getLayout().getBuildDirectory().dir("byteops/modify-classes");
        Provider<Directory> stubsDir = project.getLayout().getBuildDirectory().dir("byteops/stubs");
        Provider<Directory> projectClassesDir = project.getLayout().getBuildDirectory().dir("classes/java/main");
        Provider<File> configFile = project.provider(() -> resolveConfigFile(project, extension.getConfigName().get()));

        TaskProvider<Sync> classpathTask = project.getTasks().register(CLASSPATH_TASK_NAME, Sync.class, task -> {
            task.setGroup(TASK_GROUP);
            task.setDescription("Copies the compile classpath jars of the project into build/byteops/classpath");
            task.from(project.getConfigurations().getByName("compileClasspath"));
            task.into(classpathDir);
        });

        project.getTasks().register(GENERATE_TASK_NAME, JavaExec.class, task -> {
            task.setGroup(TASK_GROUP);
            task.setDescription("Generates compile-time stubs (build/byteops/stubs/" + STUBS_JAR_NAME
                    + ") from the ByteOps config; run it before compiling");
            task.dependsOn(classpathTask);
            task.getMainClass().set(MAIN_CLASS);
            task.setClasspath(project.files(pluginLocation(), classpathDir));

            task.doFirst(t -> task.setArgs(buildArgs(
                    configFile.get(),
                    classpathDir.get().getAsFile(),
                    main,
                    modifyClassesDir.get().getAsFile(),
                    stubsDir.get().getAsFile(),
                    projectClassesDir.get().getAsFile())));

            task.getInputs().file(configFile).withPropertyName("byteopsConfig");
            task.getInputs().files(main.getJava()).withPropertyName("byteopsSources");
            task.getOutputs().dir(stubsDir).withPropertyName("byteopsStubs");
        });

        project.afterEvaluate(StubsGeneratorPlugin::replaceCompileClasspaths);
    }

    private static void replaceCompileClasspaths(Project project) {
        SourceSetContainer sourceSets = project.getExtensions().getByType(SourceSetContainer.class);
        SourceSet main = sourceSets.getByName(SourceSet.MAIN_SOURCE_SET_NAME);

        FileCollection stubs = project.files(stubsJar(project));
        main.setCompileClasspath(stubs);
        project.getTasks().named(JavaPlugin.COMPILE_JAVA_TASK_NAME, JavaCompile.class, task -> task.setClasspath(stubs));

        SourceSet test = sourceSets.findByName(SourceSet.TEST_SOURCE_SET_NAME);
        if (test == null) {
            return;
        }
        FileCollection testStubs = project.files(stubs, main.getOutput(),
                project.getConfigurations().getByName("testCompileClasspath"));
        test.setCompileClasspath(testStubs);
        project.getTasks().named(JavaPlugin.COMPILE_TEST_JAVA_TASK_NAME, JavaCompile.class, task -> task.setClasspath(testStubs));
    }

    private static File stubsJar(Project project) {
        File dir = project.getLayout().getBuildDirectory().dir("byteops/stubs").get().getAsFile();
        return new File(dir, STUBS_JAR_NAME);
    }

    private static List<String> buildArgs(File configFile, File classpathDir, SourceSet main, File modifyClassesDir,
                                          File outputDir, File projectClassesDir) {
        List<String> args = new ArrayList<>(6);
        args.add(configFile.getAbsolutePath());
        args.add(classpathDir.getAbsolutePath());
        args.add(main.getJava().getSrcDirs().stream()
                .map(File::getAbsolutePath)
                .sorted()
                .reduce((left, right) -> left + File.pathSeparator + right)
                .orElse(""));
        args.add(modifyClassesDir.getAbsolutePath());
        args.add(outputDir.getAbsolutePath());
        args.add(projectClassesDir.getAbsolutePath());
        return args;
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
