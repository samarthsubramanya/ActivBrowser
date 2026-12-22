plugins {
    id("activ.library")
}

android {
    namespace = "com.thingsenz.activbrowser.core.adblock"
}

dependencies {
    implementation(project(":core:data"))
}