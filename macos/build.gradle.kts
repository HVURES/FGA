import org.gradle.api.attributes.java.TargetJvmVersion
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("java-library")
    id("kotlin")
    alias(libs.plugins.ksp)
}

// bytedeco ships one natives jar per OS/architecture; pick this machine's.
// The macOS arm64 jar is what the M4 mini runs with at runtime.
val osName = System.getProperty("os.name").lowercase()
val osArch = System.getProperty("os.arch").lowercase()
val bytedecoPlatform = when {
    osName.contains("mac") && (osArch == "aarch64" || osArch == "arm64") -> "macosx-arm64"
    osName.contains("mac") -> "macosx-x86_64"
    osName.contains("windows") -> "windows-x86_64"
    osArch.contains("aarch64") || osArch.contains("arm") -> "linux-arm64"
    else -> "linux-x86_64"
}

// The classifier coordinate needs the version as a string; take it from the
// catalog library so the version stays in one place (libs.versions.toml).
val bytedecoVersion = libs.opencv.bytedeco.get().version
val openblasVersion = libs.openblas.bytedeco.get().version

dependencies {
    api(project(":libautomata"))
    api(project(":scripts"))

    implementation(libs.kotlin.stdlib)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.dagger.hilt.core)
    ksp(libs.dagger.hilt.compiler)

    implementation(libs.jna)
    implementation(libs.opencv.bytedeco)
    runtimeOnly(libs.javacpp.platform)
    runtimeOnly("org.bytedeco:opencv:$bytedecoVersion:$bytedecoPlatform")
    // OpenCV's native links OpenBLAS; the base opencv artifact carries no natives for it
    runtimeOnly("org.bytedeco:openblas:$openblasVersion:$bytedecoPlatform")

    testImplementation(platform(libs.junit.bom)) {
        because("kotlin-test comes with conflicting junit versions")
    }
    testImplementation(libs.kotlin.test)
    testImplementation(libs.willowtreeapps.assertk)
}

java {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
}

tasks.test {
    useJUnitPlatform()
}

// Same reasoning as :scripts: JUnit >= 6 ships Java 17 bytecode, which the
// Java 11 test compilation would reject.
tasks.compileTestKotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

tasks.compileTestJava {
    sourceCompatibility = JavaVersion.VERSION_17.toString()
    targetCompatibility = JavaVersion.VERSION_17.toString()
    options.release.set(17)
}

listOf(configurations.testCompileClasspath, configurations.testRuntimeClasspath).forEach { config ->
    config.configure {
        attributes {
            attribute(TargetJvmVersion.TARGET_JVM_VERSION_ATTRIBUTE, 17)
        }
    }
}