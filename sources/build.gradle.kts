plugins {
    kotlin("jvm")
    application
}

// Recipes that fetch each source and turn it into fructus series. JVM-only: it downloads files and
// writes the catalog to disk. Run with `./gradlew :sources:run --args="build"` from the repo root.
kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(project(":core"))
    implementation("com.squareup.wire:wire-moshi-adapter:6.2.0")
    implementation("com.squareup.moshi:moshi:1.15.2")
    testImplementation(kotlin("test"))
}

application {
    mainClass.set("fructus.sources.MainKt")
}

tasks.named<JavaExec>("run") {
    workingDir = rootProject.projectDir
}

tasks.test {
    useJUnitPlatform()
}
