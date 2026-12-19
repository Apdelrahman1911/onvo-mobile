@file:Suppress("UnstableApiUsage")

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

pluginManagement {
    includeBuild("build-logic")
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
        // N9: scope the JetBrains Compose dev repo to org.jetbrains.* so pre-release artifacts
        // here can't shadow arbitrary groups (e.g. androidx/com.google) resolved from stable repos.
        maven("https://maven.pkg.jetbrains.space/public/p/compose/dev") {
            content { includeGroupByRegex("org\\.jetbrains.*") }
        }
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        // N9: scope these repos to the groups they legitimately serve so neither the JetBrains
        // Compose dev channel nor JogAmp can shadow unrelated groups from the stable repos.
        maven("https://maven.pkg.jetbrains.space/public/p/compose/dev") {
            content { includeGroupByRegex("org\\.jetbrains.*") }
        }
        // Desktop WebView (KCEF) requires JogAmp Maven
        maven("https://jogamp.org/deployment/maven") {
            content { includeGroupByRegex("org\\.jogamp.*") }
        }
    }
}

rootProject.name = "onvo"

include(":core")
include(":domain")
include(":data")
include(":platform")
include(":presentation")
include(":ui")
include(":composeApp")
