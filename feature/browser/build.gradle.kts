plugins {
    id("activ.feature")
}

android {
    namespace = "com.thingsenz.activbrowser.feature.browser"


}

dependencies {
    implementation(project(":core:adblock"))
    implementation(project(":core:session"))
    implementation(project(":core:vault"))
}