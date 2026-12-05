pluginManagement {
    repositories {
        gradlePluginPortal()
        maven("https://reposilite.slne.dev/releases")
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
    id("dev.slne.surf.api.gradle.settings") version "+"
}

rootProject.name = "surf-duels"

// Api
include("surf-duels-api")

// Core
include("surf-duels-core")
include("surf-duels-core:surf-duels-core-common")
include("surf-duels-core:surf-duels-core-client")

// Client
include("surf-duels-paper")

// Microservice
include("surf-duels-microservice")
