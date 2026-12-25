pluginManagement {
    includeBuild("build-logic")
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // Mozilla Maven — only used for org.mozilla.geckoview.
        // Declared with a content filter so build tools & F-Droid can verify
        // no other artefacts are pulled from this host.
        maven {
            url = uri("https://maven.mozilla.org/maven2/")
            content { includeGroupByRegex("org\\.mozilla.*") }
        }
    }
}

rootProject.name = "ActivBrowser"
include(":app")
include(":core:data")
include(":core:ui")
include(":core:data")
include(":core:ui")
include(":core:adblock")
include(":core:engine")
include(":core:session")
include(":feature:browser")
include(":feature:home")
include(":feature:tabs")
include(":feature:library")
include(":feature:reader")
include(":feature:settings")
include(":feature:burn")
include(":core:vault")
include(":feature:locker")
