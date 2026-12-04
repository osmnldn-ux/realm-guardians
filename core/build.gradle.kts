import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    api(libs.gdx)
    testImplementation(libs.junit)
}

tasks.test {
    // Tests read the real level files, so run them from the assets folder.
    workingDir = rootProject.file("assets")
    testLogging { events("passed", "failed"); showStandardStreams = false }
}
