plugins {
    id("activ.feature")
}

android {
    namespace = "com.thingsenz.activbrowser.feature.locker"


}

dependencies {
    implementation(project(":core:vault"))
}