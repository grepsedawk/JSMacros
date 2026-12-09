pluginManagement {
    repositories {
        mavenCentral()
        gradlePluginPortal()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "0.8.0"
}

include("extension:graal:js", "extension:graal:python")

dependencyResolutionManagement {
    versionCatalogs {
        create("graalLibs") {
            from(files("extension/graal/gradle/graal.versions.toml"))
        }
    }
}

rootProject.name = "jsmacros"
