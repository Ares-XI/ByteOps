package io.byteops.sourcebuilder;

import org.gradle.api.Plugin;
import org.gradle.api.Project;
import org.gradle.api.artifacts.Configuration;
import org.gradle.api.artifacts.Dependency;
import org.gradle.api.provider.Property;
import org.gradle.api.tasks.JavaExec;
import org.gradle.api.tasks.SourceSet;
import org.gradle.api.tasks.SourceSetContainer;

import java.io.File;
import java.io.InputStream;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public class StabsGeneratorPlugin implements Plugin<Project> {
    private static final String DEFAULT_CONFIG_NAME = "$byteops.json";

    private static abstract class ByteOpsExtension {
        public abstract Property<String> getConfigName();
    }

    @Override
    public void apply(Project project) {
        ByteOpsExtension ext = project.getExtensions().create("byteops", ByteOpsExtension.class);
        ext.getConfigName().convention(DEFAULT_CONFIG_NAME);

        Configuration tooling = project.getConfigurations().create("byteopsTooling");
        Configuration sources = project.getConfigurations().create("byteopsSources");

        project.getDependencies().add("byteopsTooling", "io.byteops:byteops-stubs-generaror:1.0");

        Set<String> targets = new LinkedHashSet<>();
        project.getConfigurations().forEach(cfg -> {
            for (Dependency dep : cfg.getDependencies()) {
                if ("com.example".equals(dep.getGroup())) {
                    targets.add(dep.getGroup() + ":" + dep.getName() + ":" + dep.getVersion());
                }
            }
        });

        for (String target : targets) project.getDependencies().add("byteopsSources", target + ":sources");

        project.getConfigurations().all(cfg -> {
            var substitutions = cfg.getResolutionStrategy().getDependencySubstitution();
            for (String target : targets) {
                String name = target.split(":")[1];
                substitutions.substitute(substitutions.module(target)).using(substitutions.module("io.byteops:" + name + "-modified:1.0"));
            }
        });

        var outputDir = project.getLayout().getBuildDirectory().dir("injected-src");
        var configFile = project.provider(() -> resolveConfigResource(project, ext.getConfigName().get()));

        project.getTasks().register("generateStubs", JavaExec.class, task -> {
            task.setGroup("byteops");
            task.setDescription("Generates stubs for IDE");
            task.setClasspath(tooling);
            task.getMainClass().set("io.byteops.sourcebuilder.StubGeneratorCli");

            task.doFirst(t -> {
                File cfg = configFile.get();
                task.setArgs(List.of(
                        cfg.getAbsolutePath(),
                        sources.getAsPath(),
                        outputDir.get().getAsFile().getAbsolutePath()
                ));
            });

            task.getInputs().file(configFile);
            task.getInputs().files(sources);
            task.getOutputs().dir(outputDir);
        });

        project.getExtensions().configure(SourceSetContainer.class, sourceSets -> sourceSets.named("main", main -> main.getJava().srcDir(outputDir)));
    }

    private static File resolveConfigResource(Project project, String configName) {
        SourceSetContainer sourceSets = project.getExtensions().getByType(SourceSetContainer.class);
        SourceSet main = sourceSets.getByName("main");

        for (File dir : main.getResources().getSrcDirs()) {
            File candidate = new File(dir, configName);
            if (candidate.isFile()) {
                return candidate;
            }
        }

        ClassLoader cl = StabsGeneratorPlugin.class.getClassLoader();
        URL url = cl.getResource(configName);
        if (url != null) {
            try {
                if ("file".equals(url.getProtocol())) return new File(url.toURI());
                File tmp = File.createTempFile("byteops-", "-" + sanitize(configName));
                tmp.deleteOnExit();
                try (InputStream in = url.openStream()) {
                    Files.copy(in, tmp.toPath(), StandardCopyOption.REPLACE_EXISTING);
                }
                return tmp;
            } catch (Exception e) {
                throw new IllegalStateException("Failed to resolve config resource '" + configName + "' from plugin classpath", e);
            }
        }

        throw new IllegalStateException("Config resource '" + configName + "' not found. " + "Looked in project resources " + main.getResources().getSrcDirs() + " and in plugin classpath. " + "Set 'byteops { configName = \"...\" }' or provide the resource.");
    }

    private static String sanitize(String name) {
        return name.replace('/', '_').replace('\\', '_');
    }
}