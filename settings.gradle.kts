plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = "minigit"

include("minigit-core", "minigit-cli", "minigit-api")
