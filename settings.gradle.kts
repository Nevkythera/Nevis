pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        maven("https://repo1.maven.org/maven2/")
        maven("https://mirrors.cloud.tencent.com/nexus/repository/maven-public/")
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    // AGP 9 / Gradle 9.6 对齐 NevaX：仓库统一在 settings 声明。
    repositoriesMode.set(RepositoriesMode.PREFER_SETTINGS)
    repositories {
        google()
        mavenCentral()
        maven("https://mirrors.cloud.tencent.com/nexus/repository/maven-public/")
        // YukiHook 备用仓库（Sonatype-OSS 故障时兜底）
        maven("https://raw.githubusercontent.com/HighCapable/maven-repository/main/repository/releases")
    }
}

// Nevis - UI enhancement Xposed module for OnyxUI.
rootProject.name = "Nevis"
include(":app")

// COUI 2.3.0 vendored as local Kotlin Multiplatform modules (aligned with NevaX).
// 与 NevaX 同源：overscroll 的真实阻尼 offset 需暴露给共享元素转场控制器。
listOf("core", "shader", "squircle", "ui", "preference", "icons", "blur")
    .forEach { component ->
        val module = "coui-$component"
        include(":$module")
        project(":$module").projectDir = file("third_party/coui/$module")
    }
