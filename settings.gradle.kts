pluginManagement {
    includeBuild("build-logic")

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

rootProject.name = "android-mail"

include(
    ":app",
    ":benchmark",
    ":core:common",
    ":core:data",
    ":core:database",
    ":core:datastore",
    ":core:jmap",
    ":core:model",
    ":core:ui",
    ":feature:auth",
    ":feature:calendar",
    ":feature:contacts",
    ":feature:mail",
    ":feature:settings",
    ":lib:emailhtml",
    ":lib:jscalendar",
    ":lib:sieve",
    ":lib:vcard",
    ":tools:l10n",
)
