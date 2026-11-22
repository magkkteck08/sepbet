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
rootProject.name = "cutroom"
include(
    ":app",
    ":core:common", ":core:database", ":core:media", ":core:recording",
    ":core:processing", ":core:rendering", ":core:design",
    ":feature:home", ":feature:recorder", ":feature:editor", ":feature:timeline",
    ":feature:colour", ":feature:audio", ":feature:text", ":feature:showcase",
    ":feature:projects", ":feature:export", ":feature:subscription",
    ":data", ":domain"
)
