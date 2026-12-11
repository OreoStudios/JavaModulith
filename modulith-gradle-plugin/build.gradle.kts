plugins {
    id("java-gradle-plugin")
}
gradlePlugin {
    plugins {
        create("javaModulith") {
            id = "dev.oreo.java-modulith"
            implementationClass = "dev.oreo.javamodulith.gradle.JavaModulithPlugin"
            displayName = "JavaModulith"
            description = "Compile-time module verification and architecture documentation"
        }
    }
}
dependencies {
    testImplementation(gradleTestKit())
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}
