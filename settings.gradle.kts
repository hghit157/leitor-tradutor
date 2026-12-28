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
        // JitPack: só para o Injekt (fork null2264) do runtime Mihon.
        maven { url = uri("https://jitpack.io") }
    }
}
rootProject.name = "LeitorTradutor"
include(":app")
