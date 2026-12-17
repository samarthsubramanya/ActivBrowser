import org.gradle.kotlin.dsl.`kotlin-dsl`

plugins {
   `kotlin-dsl`
}

dependencies {
    implementation(libs.gradle.android)
    implementation(libs.gradle.kotlin)
    implementation(libs.gradle.compose)
    implementation(libs.gradle.ksp)
}