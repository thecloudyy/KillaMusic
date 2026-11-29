plugins {
    kotlin("jvm")
    application
}

kotlin { jvmToolchain(21) }
application { mainClass.set("com.killa.backend.MainKt") }
sourceSets.main {
    kotlin.srcDir("../app/src/main/kotlin")
    kotlin.include("com/killa/backend/**", "com/killa/music/youtube/**", "com/killa/music/model/**", "com/killa/music/util/TimeFormatter.kt")
}
dependencies {
    implementation("com.github.MetrolistGroup.innertubex:innertubex:v0.13.1")
    implementation("io.ktor:ktor-client-okhttp:3.6.0")
    implementation("io.ktor:ktor-client-content-negotiation:3.6.0")
    implementation("io.ktor:ktor-serialization-kotlinx-json:3.6.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
}
