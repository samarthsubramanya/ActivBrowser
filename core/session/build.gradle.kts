plugins {
    id("activ.compose")
}

android {
    namespace = "com.thingsenz.activbrowser.core.session"

}

dependencies {
    api(project(":core:engine")) // Tab has an EngineSession
    implementation(project(":core:adblock"))
    implementation(project(":core:data"))
    implementation(libs.androidx.lifecycle.runtime.ktx)
}