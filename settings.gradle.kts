rootProject.name = "snowlib"

pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

include(":snowlib-api", ":snowlib-core", ":snowlib-plugin")
include(":mappings:platform:paper", ":mappings:platform:spigot", ":mappings:platform:folia")
