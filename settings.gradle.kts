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

rootProject.name = "PDFNote"

include(":app")
include(":core:renderer")
include(":core:annotations")
include(":core:storage")
include(":ui:viewer")
include(":ui:components")
include(":ui:theme")
include(":ui:home")
