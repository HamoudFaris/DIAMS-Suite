pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "DIAMS-Suite"
include(":core-database")
include(":core-mikrotik-v6")
include(":network-print")
include(":management-app")
include(":accounting-app")