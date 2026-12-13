@file:OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)

plugins {
    kotlin("multiplatform")
    id("com.squareup.wire")
}

// The core is common code only, on the same targets as the tutilis forecast engine, so the engine
// can depend on it everywhere it builds. Importers (spreadsheet readers) will be JVM-only modules.
kotlin {
    // Wire's repeated-field decoder emits `list!!` after populating `list`, which the compiler
    // reports as an unnecessary assertion. There is no per-file switch for generated code.
    compilerOptions {
        freeCompilerArgs.add("-Xwarning-level=UNNECESSARY_NOT_NULL_ASSERTION:disabled")
    }

    jvm()
    iosArm64()
    iosSimulatorArm64()
    wasmJs {
        browser()
    }

    jvmToolchain(17)

    sourceSets {
        commonMain.dependencies {
            api("com.squareup.wire:wire-runtime:6.2.0")
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

// The model is defined in src/commonMain/proto/fructus/v1/. Wire generates its Kotlin into the build
// directory on every build, so generated code is never edited or committed.
wire {
    sourcePath {
        srcDir("src/commonMain/proto")
    }
    kotlin {}
}
