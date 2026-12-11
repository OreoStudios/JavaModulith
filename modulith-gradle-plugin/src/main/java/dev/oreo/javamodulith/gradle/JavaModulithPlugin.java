package dev.oreo.javamodulith.gradle;

import org.gradle.api.GradleException;
import org.gradle.api.Plugin;
import org.gradle.api.Project;
import org.gradle.api.tasks.compile.JavaCompile;
import java.nio.file.*;
import java.util.*;

/** Verification and documentation for explicit processor-generated module metadata. */
public final class JavaModulithPlugin implements Plugin<Project> {
    @Override public void apply(Project project) {
        project.getPluginManager().apply("java");
        var compile = project.getTasks().named("compileJava", JavaCompile.class);
        var verify = project.getTasks().register("verifyModulith", task -> {
            task.setGroup("verification");
            task.setDescription("Validate the annotation processor module index.");
            task.dependsOn(compile);
            task.doLast(t -> read(index(compile.get())));
        });
        var docs = project.getTasks().register("modulithDocs", task -> {
            task.setGroup("documentation");
            task.dependsOn(verify);
            task.doLast(t -> {
                var entries = read(index(compile.get()));
                StringBuilder md = new StringBuilder("# JavaModulith explicit declarations\n\n");
                StringBuilder graph = new StringBuilder("flowchart LR\n");
                Map<String,String> nodes = new LinkedHashMap<>();
                for (String id : entries.keySet()) nodes.put(id, "n" + nodes.size());
                for (var entry : entries.entrySet()) {
                    String id = entry.getKey();
                    String[] fields = entry.getValue();
                    md.append("## ").append(id).append("\n\n").append("Declaration: ").append(fields[1]).append("\n\n");
                    if (!fields[2].isBlank()) {
                        for (String dependency : fields[2].split(",")) {
                            String target = dependency.split("::", 2)[0];
                            nodes.computeIfAbsent(target, key -> "n" + nodes.size());
                            graph.append("  ").append(nodes.get(id)).append(" --> ").append(nodes.get(target)).append('\n');
                            md.append("- Depends on ").append(dependency).append('\n');
                        }
                    }
                    md.append('\n');
                }
                nodes.forEach((id, node) -> graph.append("  ").append(node).append("[\"").append(id).append("\"]\n"));
                Path output = project.getLayout().getBuildDirectory().dir("reports/modulith").get().getAsFile().toPath();
                try {
                    Files.createDirectories(output);
                    Files.writeString(output.resolve("modules.md"), md);
                    Files.writeString(output.resolve("modules.mmd"), graph);
                } catch (java.io.IOException ex) { throw new GradleException("Cannot write Modulith report", ex); }
            });
        });
        project.getTasks().register("modulithGraph", task -> { task.setGroup("documentation"); task.dependsOn(docs); });
        project.getTasks().register("modulithTest", task -> { task.setGroup("verification"); task.dependsOn("test"); });
    }

    private static Path index(JavaCompile compile) {
        return compile.getDestinationDirectory().get().getAsFile().toPath().resolve("META-INF/java-modulith/modules.idx");
    }
    private static Map<String,String[]> read(Path index) {
        if (!Files.isRegularFile(index)) throw new GradleException(
                "No explicit module index. Configure modulith-processor as annotationProcessor and declare @ApplicationModule.");
        Map<String,String[]> result = new LinkedHashMap<>();
        try {
            for (String line : Files.readAllLines(index)) {
                String[] fields = line.split("\\|", -1);
                if (fields.length != 3 || !fields[0].matches("[a-zA-Z][a-zA-Z0-9_.-]*") || fields[1].isBlank())
                    throw new GradleException("Malformed module metadata: " + line);
                if (result.putIfAbsent(fields[0], fields) != null)
                    throw new GradleException("Duplicate module: " + fields[0]);
                if (!fields[2].isBlank()) for (String dep : fields[2].split(",", -1)) {
                    if (!dep.matches("[a-zA-Z][a-zA-Z0-9_.-]*(::[a-zA-Z][a-zA-Z0-9_.-]*)?"))
                        throw new GradleException("Malformed dependency: " + dep);
                }
            }
        } catch (java.io.IOException ex) { throw new GradleException("Cannot read Modulith metadata", ex); }
        return result;
    }
}
