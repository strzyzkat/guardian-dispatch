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

rootProject.name = "guardian"

include(":core:contract")
include(":core:model")
include(":core:common")
include(":core:designsystem")

include(":engine:detection")
include(":engine:calibration")

include(":sensing:android")
include(":sensing:injection")

include(":service:monitor")
include(":emergency:dispatch")

include(":data:location")
include(":data:health")
include(":data:persistence")

include(":feature:onboarding")
include(":feature:home")
include(":feature:contacts")
include(":feature:settings")
include(":feature:incidents")
include(":feature:countdown")
include(":feature:diagnostics")

include(":app")
