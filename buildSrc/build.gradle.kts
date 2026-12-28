plugins {
    `kotlin-dsl`
}

repositories {
    gradlePluginPortal()
}

dependencies {
    implementation(libs.errorprone.gradle)
    implementation(libs.spotless.gradle)
    implementation(libs.spring.boot.gradle)
}
