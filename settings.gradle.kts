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
rootProject.name = "muse"
include(":app")
// Заглушка вместо Spotify для проверки на эмуляторе. В APK для телефона не попадает.
include(":fakeplayer")
