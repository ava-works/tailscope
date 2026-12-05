pluginManagement {
    repositories {
        // Local offline mirror (VM: Java TLS through the egress proxy stalls;
        // artifacts are curl-downloaded into this file repo — see build-tools/mirror_loop.py)
        maven { url = uri("file:///home/hatch/workspace/superteam/long-tail-seeker/local-maven") }
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        // Local offline mirror first (see pluginManagement note above)
        maven { url = uri("file:///home/hatch/workspace/superteam/long-tail-seeker/local-maven") }
        google()
        mavenCentral()
    }
}

rootProject.name = "tailscope"
include(":app")
