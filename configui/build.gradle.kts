plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.compose.multiplatform)
}

dependencies {
    implementation(project(":scripts"))
    implementation(project(":macos"))
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
}

// Match :scripts/:macos/:host: library bytecode stays at 11; the root pins the
// toolchain to 21, and Kotlin's JVM-target validation requires compileJava to agree.
java {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
}

compose.desktop {
    application {
        mainClass = "io.github.fate_grand_automata.configui.MainKt"
    }
}
