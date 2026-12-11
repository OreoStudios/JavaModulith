dependencies {
    api(project(":modulith-core"))
    compileOnly("io.opentelemetry:opentelemetry-api:1.43.0")
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}
