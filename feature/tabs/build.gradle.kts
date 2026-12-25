plugins {
    id("activ.feature")
}

android {
    namespace = "com.thingsenz.activbrowser.feature.tabs"


}

dependencies {
    implementation(project(":core:session"))
}