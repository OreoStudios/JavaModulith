package dev.oreo.javamodulith.gradle;

import org.gradle.testkit.runner.GradleRunner;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import static org.junit.jupiter.api.Assertions.*;

class PluginTest {
    @TempDir Path project;
    @Test void generatesReportsFromIndex() throws Exception {
        Files.writeString(project.resolve("settings.gradle"), "rootProject.name='fixture'");
        Files.writeString(project.resolve("build.gradle"), """
            plugins { id 'dev.oreo.java-modulith' }
            tasks.named('compileJava') {
                enabled = false
            }
            """);
        Path index = project.resolve("build/classes/java/main/META-INF/java-modulith/modules.idx");
        Files.createDirectories(index.getParent());
        Files.writeString(index, "billing.v1|example.Billing|\norders|example.Orders|billing.v1::payments\n");
        var result = GradleRunner.create().withProjectDir(project.toFile()).withPluginClasspath()
            .withArguments("modulithDocs", "--stacktrace").build();
        assertTrue(Files.readString(project.resolve("build/reports/modulith/modules.md")).contains("billing.v1::payments"));
        assertTrue(Files.readString(project.resolve("build/reports/modulith/modules.mmd")).contains("flowchart LR"));
    }
}
