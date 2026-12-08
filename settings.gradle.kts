pluginManagement {
    repositories {
        maven("https://repo1.maven.org/maven2/")
        maven("https://mirrors.cloud.tencent.com/nexus/repository/maven-public/")
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        maven("https://repo1.maven.org/maven2/")
        maven("https://mirrors.cloud.tencent.com/nexus/repository/maven-public/")
    }
}

// Nevis - UI enhancement Xposed module for custom ROMs.
rootProject.name = "Nevis"
include(":app")
