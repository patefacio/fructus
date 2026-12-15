@file:OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)

plugins {
    kotlin("multiplatform")
}

// Portfolio analysis over annual returns: a back-test engine, the usual metrics, and the analysis
// across every N-year period that gives withdrawal rates and Bengen's SAFEMAX. Common code only, on
// the same targets as :core, so an app can take the data without this module or with it.
kotlin {
    jvm()
    iosArm64()
    iosSimulatorArm64()
    wasmJs {
        browser()
    }

    jvmToolchain(17)

    sourceSets {
        commonMain.dependencies {
            api(project(":core"))
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

// The jvm tests read the published series in ../data, so they run from this module's directory.
tasks.withType<Test>().configureEach {
    workingDir = projectDir
}
