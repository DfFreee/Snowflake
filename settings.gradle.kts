@file:Suppress("UnstableApiUsage")
pluginManagement {
    val isCiBuild = System.getenv("CI")?.equals("true", ignoreCase = true) == true
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        if (!isCiBuild) {
            maven { url = uri("https://maven.aliyun.com/repository/public") }
            maven { url = uri("https://maven.aliyun.com/repository/central") }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    val isCiBuild = System.getenv("CI")?.equals("true", ignoreCase = true) == true
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        if (!isCiBuild) {
            maven { url = uri("https://maven.aliyun.com/repository/public") }
            maven { url = uri("https://maven.aliyun.com/repository/central") }
        }
        mavenCentral()
    }
}

rootProject.name = "Snowflake"
include(":app")
include(":ncmapi")
