plugins {
   id("activ.library")
}

android {
    namespace = "com.thingsenz.activbrowser.core.vault"

}

dependencies {
    implementation(project(":core:data"))
    testImplementation(libs.org.json)
}