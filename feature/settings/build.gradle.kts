plugins {
    id("activ.feature")
}

android {
    namespace = "com.thingsenz.activbrowser.feature.settings"


}

dependencies {
    implementation(project(":core:adblock"))
}