pluginManagement {
    repositories {
        google()
        if (providers.gradleProperty("centralMirror").isPresent) {
            maven { url = uri(providers.gradleProperty("centralMirror").get()) }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        if (providers.gradleProperty("centralMirror").isPresent) {
            maven { url = uri(providers.gradleProperty("centralMirror").get()) }
        }
        mavenCentral()
    }
}

rootProject.name = "OurStory"
include(":app")
