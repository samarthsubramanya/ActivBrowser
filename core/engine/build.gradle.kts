plugins {
    id("activ.library")
}

android {
    namespace = "com.thingsenz.activbrowser.core.engine"


}

dependencies {
    implementation(project(":core:adblock"))
    implementation(project(":core:data"))
    implementation(libs.androidx.webkit)
    implementation(libs.geckoview)
}