import org.gradle.api.artifacts.VersionCatalogsExtension

plugins {
    id("com.android.library")
}

val libs = extensions.getByType<VersionCatalogsExtension>().named("libs")

android {
    compileSdk {
        version = release(37) {minorApiLevel = 2}
    }
    defaultConfig {
        minSdk = 30
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(libs.findLibrary("androidx-core-ktx").get())
    implementation(libs.findLibrary("kotlinx-coroutines-android").get())
    testImplementation(libs.findLibrary("junit").get())
}