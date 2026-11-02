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
        // Only for libadb-android (setup without a computer); nothing else comes from JitPack.
        maven("https://jitpack.io") { content { includeGroup("com.github.MuntashirAkon") } }
    }
}

rootProject.name = "AerialLauncher"
include(":app")
include(":baselineprofile")
