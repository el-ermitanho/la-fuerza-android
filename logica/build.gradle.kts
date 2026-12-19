import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Lógica del monitor sin nada de Android: se prueba (y se le mide la mutación) en la JVM.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.pitest)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
    }
}

dependencies {
    testImplementation(libs.junit)
}

// Mutación con PIT: `./gradlew :logica:pitest` → logica/build/reports/pitest/index.html
pitest {
    pitestVersion = libs.versions.pitest
    targetClasses = setOf("io.github.el_ermitanho.lafuerza.monitor.*")
    mutators = setOf("STRONGER")
    // Comprobaciones que añade el compilador de Kotlin: quitarlas no cambia nada y ensucian el puntaje.
    avoidCallsTo = setOf("kotlin.jvm.internal")
    mutationThreshold = 90
    outputFormats = setOf("HTML", "XML")
    timestampedReports = false
}
