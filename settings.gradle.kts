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

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

rootProject.name = "YallTV"

include(":app")

include(":core:common")
include(":core:data")
include(":core:database")
include(":core:datastore")
include(":core:designsystem")
include(":core:security")
include(":core:testing")

include(":core:network")
include(":core:updates")
include(":core:companion")
include(":core:tvhome")
include(":core:reminders")
include(":core:player")

include(":data:playlist")
include(":data:xtream")
include(":data:stalker")
include(":data:jellyfin")
include(":data:smb")
include(":data:epg")


include(":domain")

include(":feature:home")
include(":feature:player")
include(":feature:sources")
include(":feature:live")
include(":feature:movies")
include(":feature:series")
include(":feature:search")
include(":feature:settings")
include(":feature:profiles")
