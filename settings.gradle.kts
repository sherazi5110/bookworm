// Google's mirror of Maven Central comes first: it holds the same files and is not rate limited
fun RepositoryHandler.all() {
    google()
    maven("https://maven-central.storage-download.googleapis.com/maven2/")
    mavenCentral()
}
pluginManagement {
    repositories {
        google()
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { all() }
}
rootProject.name = "Bookworm"
include(":app")
