# Gradle plugin

The optional dev.oreo.java-modulith Gradle plugin provides verifyModulith, modulithDocs, modulithGraph and modulithTest. Apply the plugin and configure modulith-processor as an annotationProcessor in the application.

The processor writes META-INF/java-modulith/modules.idx during compilation. The documentation tasks produce Markdown and Mermaid in build/reports/modulith. The index represents explicit source declarations, not convention-only modules or runtime instance bindings; use runtime.architectureJson() for the complete assembled runtime. Compilation validation remains declaration-based, not whole-program bytecode/reference analysis.
