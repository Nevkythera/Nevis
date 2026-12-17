pluginManagement {
    repositories {
        maven("https://repo1.maven.org/maven2/")
        maven("https://mirrors.cloud.tencent.com/nexus/repository/maven-public/")
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        maven("https://repo1.maven.org/maven2/")
        maven("https://mirrors.cloud.tencent.com/nexus/repository/maven-public/")
        // YukiHook 备用仓库（Sonatype-OSS 故障时兜底）
        maven("https://raw.githubusercontent.com/HighCapable/maven-repository/main/repository/releases")
    }
}

// Nevis - UI enhancement Xposed module for OnyxUI.
rootProject.name = "Nevis"
include(":app")
