@file:OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)

plugins {
    kotlin("multiplatform")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
}

// The explorer: a page that answers four questions about a portfolio's history, in the browser
// (wasm, public series only) and on the desktop (jvm, public and local series).
//   web:     ./gradlew :explorer:wasmJsBrowserDevelopmentRun   (http://localhost:8080)
//   desktop: ./gradlew :explorer:run
kotlin {
    jvm()
    wasmJs {
        browser {
            commonWebpackConfig {
                outputFileName = "explorer.js"
            }
        }
        binaries.executable()
    }

    jvmToolchain(17)

    sourceSets {
        commonMain.dependencies {
            implementation(project(":analysis"))
            // Tutilis's own controls and theme (MIT, Maven Central), so the explorer looks like Tutilis.
            implementation("com.plusauri:ui-kit:0.7.0")
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.ui)
            // The Tutilis and Plusauri marks in the footer.
            implementation(compose.components.resources)
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
            // Series and source descriptions read as plain JSON trees, the same on every target.
            implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")
        }
        jvmMain.dependencies {
            implementation(compose.desktop.currentOs)
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.10.2")
        }
        jvmTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

// The web page serves the public series from data/, copied in at build time, so the explorer
// always shows what the repository publishes. Local-only series never reach the web build.
val copyPublicData by tasks.registering(Sync::class) {
    from(rootProject.layout.projectDirectory.dir("data"))
    into(layout.buildDirectory.dir("public-data/data"))
}
kotlin.sourceSets.named("wasmJsMain") {
    resources.srcDir(copyPublicData.map { it.destinationDir.parentFile })
}

compose.resources {
    packageOfResClass = "fructus.explorer.resources"
}

compose.desktop {
    application {
        mainClass = "fructus.explorer.MainKt"
    }
}

tasks.withType<JavaExec>().configureEach {
    workingDir = rootProject.projectDir
}

tasks.withType<Test>().configureEach {
    workingDir = rootProject.projectDir
}
