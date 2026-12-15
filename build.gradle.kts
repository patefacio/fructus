plugins {
    kotlin("multiplatform") version "2.3.20" apply false
    kotlin("jvm") version "2.3.20" apply false
    // The same Wire as tutilis, so the generated types meet cleanly where tutilis maps them.
    id("com.squareup.wire") version "6.2.0" apply false
    // The explorer's UI: the same Compose Multiplatform as tutilis.
    id("org.jetbrains.compose") version "1.11.1" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.3.20" apply false
}

allprojects {
    group = "com.plusauri"
    version = "0.1.0-SNAPSHOT"
}
