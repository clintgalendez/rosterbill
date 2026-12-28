import java.time.Duration
import org.springframework.boot.gradle.plugin.SpringBootPlugin

plugins {
    java
    id("org.springframework.boot")
    id("com.diffplug.spotless")
    id("net.ltgt.errorprone")
}

val libs = versionCatalogs.named("libs")

group = "io.rosterbill"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

dependencyLocking {
    lockAllConfigurations()
    lockMode = LockMode.STRICT
}

dependencies {
    implementation(platform(SpringBootPlugin.BOM_COORDINATES))
    errorprone(libs.findLibrary("errorprone-core").get())
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<JavaCompile>().configureEach {
    // Otherwise a run that does both can compile a file while it is being rewritten.
    mustRunAfter("spotlessApply")
    // "processing" only reports annotations that no annotation processor claims, such as Spring's.
    options.compilerArgs.addAll(listOf("-Xlint:all,-processing", "-Werror", "-parameters"))
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    // A test that hangs should fail rather than hold up the build.
    timeout = Duration.ofMinutes(4)
    // Both services test against the event examples stored here.
    inputs.dir(rootDir.resolve("contracts")).withPathSensitivity(PathSensitivity.RELATIVE)
    // Mockito attaches its agent at runtime, which newer JDKs warn about unless it is allowed.
    jvmArgs("-XX:+EnableDynamicAgentLoading")
    testLogging {
        events("failed", "skipped")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}

spotless {
    java {
        googleJavaFormat(libs.findVersion("google-java-format").get().requiredVersion)
    }
}
