import org.gradle.api.attributes.java.TargetJvmVersion
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("java-library")
    id("kotlin")
    alias(libs.plugins.ksp)
    alias(libs.plugins.kotlin.serialization)
    application
}

// bytedeco ships one natives jar per OS/architecture; pick this machine's.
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
    implementation(project(":macos"))
    implementation(project(":scripts"))
    implementation(project(":libautomata"))

    implementation(libs.kotlin.stdlib)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.dagger)
    // Plain Dagger for the headless @Component; :macos and :libautomata/:scripts
    // already generate @Inject factories with their own KSP run.
    ksp(libs.dagger.compiler)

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

application {
    mainClass.set("io.github.fate_grand_automata.host.MainKt")
}