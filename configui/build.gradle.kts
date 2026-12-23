import org.gradle.api.attributes.java.TargetJvmVersion
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.compose.multiplatform)
}

dependencies {
    implementation(project(":scripts"))
    implementation(project(":macos"))
    implementation(project(":host"))
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation("org.jetbrains.compose.material:material-icons-core:1.7.3")

    testImplementation(platform(libs.junit.bom)) {
        because("kotlin-test comes with conflicting junit versions")
    }
    testImplementation(libs.kotlin.test)
    testImplementation(libs.willowtreeapps.assertk)
}

// Match :scripts/:macos/:host: library bytecode stays at 11; the root pins the
// toolchain to 21, and Kotlin's JVM-target validation requires compileJava to agree.
java {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
}

// Package the app on the JetBrains Runtime (JBR): JBR's macOS AWT fixes the
// keyboard-focus defect that drops typing after a window-focus switch (Temurin
// reproduces it). The JBR home is supplied via the `jbrHome` Gradle property so
// no machine-specific path is committed; when unset, the build falls back to the
// build JDK. The JBR SDK ships jlink/jpackage, so createDistributable jlinks a
// JBR-based runtime natively - no post-packaging bundle surgery.
val jbrProp = providers.gradleProperty("jbrHome")
val jbrHome: String? = if (jbrProp.isPresent) jbrProp.get() else null

compose.desktop {
    application {
        mainClass = "io.github.fate_grand_automata.configui.MainKt"
        if (jbrHome != null) {
            javaHome = jbrHome
        }
    }
}

tasks.test {
    useJUnitPlatform()
}

// Same reasoning as :macos: JUnit >= 6 ships Java 17 bytecode, which the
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
