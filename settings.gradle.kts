pluginManagement {
    repositories {
        google()
        maven { url = uri("https://maven-central.storage-download.googleapis.com/maven2/") } // Google's copy of Maven Central: not rate-limited like repo.maven.apache.org
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        maven { url = uri("https://maven-central.storage-download.googleapis.com/maven2/") } // Google's copy of Maven Central: not rate-limited like repo.maven.apache.org
        mavenCentral()
    }
}
rootProject.name = "NotifTiles"
include(":app")
