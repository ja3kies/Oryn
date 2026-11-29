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

dependencyResolutionManagement.versionCatalogs.create("libs") {
    from(files("../../gradle/libs.versions.toml"))
    version("agp", "9.2.1")
    version("kotlin", "2.3.21")
    version("ksp", "2.3.9")
    version("room", "2.8.4")
}

rootProject.name = "OrynHotSwan"
include(":app")
project(":app").projectDir = file("../../app")
