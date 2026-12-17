plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.thingsenz.activbrowser.core.data"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        minSdk = 30

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }


}

dependencies {
    implementation(libs.androidx.datastore.preferences)
}