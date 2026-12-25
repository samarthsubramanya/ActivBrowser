plugins {
    id("activ.feature")
}

android {
    namespace = "com.thingsenz.activbrowser.feature.library"


}

dependencies {
    implementation(project(":core:vault"))
}