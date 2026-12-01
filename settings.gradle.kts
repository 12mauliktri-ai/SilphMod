val centralMirror = "https://maven-central.storage-download.googleapis.com/maven2/"
pluginManagement { repositories { google(); maven(centralMirror); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); maven(centralMirror); mavenCentral() }
}
rootProject.name = "SilphMod"
include(":app")
