pluginManagement {
    repositories {
        google()
        // Use the canonical Maven mirror before Maven Central to reduce
        // transient Central rate-limit failures in CI.
        maven { url = uri("https://repo1.maven.org/maven2") }
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        maven { url = uri("https://repo1.maven.org/maven2") }
        mavenCentral()
    }
}
rootProject.name = "DJ-FULANI-AI"
include(":app")
