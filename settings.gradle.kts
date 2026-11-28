// Horizon Home: the launcher (app) plus CloudStream's extension library, compiled from the pinned upstream
// sources (run scripts/fetch-upstream.sh first), the same way Stream Goat builds it.
pluginManagement {
    repositories {
        google()
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        gradlePluginPortal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        maven("https://maven-central.storage-download.googleapis.com/maven2/") {
            content { excludeGroupByRegex("(?i)com\\.github\\.teamnewpipe.*") }
        }
        mavenCentral {
            content { excludeGroupByRegex("(?i)com\\.github\\.teamnewpipe.*") }
        }
        maven("https://jitpack.io")
    }
}

rootProject.name = "horizon-home"
include(":cs-library", ":launcher")
