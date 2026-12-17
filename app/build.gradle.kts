/*
 * Nevis - Xposed enhancement module for OnyxUI
 * Public release source. Build with Android Gradle Plugin + Kotlin.
 */
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.Nevkythera.OnyxUIEnhance.Nevis"
    compileSdk = 36
    // 显式指定 buildToolsVersion，避免 AGP 回落到默认的 35.0.0
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "com.Nevkythera.OnyxUIEnhance.Nevis"
        // ★ 目标平台为 Android 11（API 30），最低与目标版本均设为 30。
        //
        //   minSdk 30：模块 APK 自身也必须能装进 Android 11 设备。
        //   targetSdk 30：不声明更高的 target，避免 Android 12+ 才有的
        //     行为变更（如 SplashScreen API、Monet 系统取色）在编译期被引入。
        minSdk = 30
        targetSdk = 30
        versionCode = 397
        versionName = "0.5.26"

        // 仅打包 arm64-v8a 原生库
        ndk {
            abiFilters += listOf("arm64-v8a")
        }
    }

    signingConfigs {
        create("release") {
            // Release signing credentials are supplied via environment variables.
            // The keystore file is intentionally NOT shipped in this repository.
            storeFile = file(System.getenv("NEVIS_KEYSTORE") ?: "../release-key.jks")
            storePassword = System.getenv("NEVIS_STORE_PASSWORD") ?: ""
            keyAlias = System.getenv("NEVIS_KEY_ALIAS") ?: "release"
            keyPassword = System.getenv("NEVIS_KEY_PASSWORD") ?: ""
        }
    }

    buildTypes {
        release {
            // R8 收缩 + 混淆：把 material3/compose 等依赖的未用代码裁掉。
            // proguard-rules.pro 已保留 libxposed 入口类。
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs["release"]
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }

    buildFeatures {
        compose = true
        // NevisApp 的崩溃报告要打印 versionName / versionCode
        buildConfig = true
    }

    lint {
        //
        // ★ 必须关掉 `ExpiredTargetSdkVersion`：
        //   它是 Google Play 的上架要求（target SDK ≥ 33），而本模块**不上架 Play**，
        //   且目标平台就是 Android 11 —— targetSdk 必须钉在 30（抬到 33 会让
        //   Android 12+ 的行为变更在 A11 设备上以兼容模式跑偏，且引入编译期
        //   SplashScreen / Monet 等 A12 符号，正是本模块要避开的东西）。
        //
        //   只关这一项，其余致命项仍然拦住（abortOnError 保持默认 true）。
        disable += "ExpiredTargetSdkVersion"
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

// 把 androidx.compose.material3:material3 钉在 1.4.0-alpha16（保留 MD3E
// expressive API）。material-kolor 的传递依赖会拉入更高的 material3 正式版，
// 那里 MaterialExpressiveTheme / MotionScheme 已被标 internal，无法引用。
//
// ★ 只锁 material3 一项：其余 androidx.compose.* 交给依赖方自己解析
//   （CSE 里那条注释提到的 miuix 约束在本模块已不存在，miuix-blur 已剔除）。
configurations.all {
    resolutionStrategy.eachDependency {
        if (requested.group == "androidx.compose.material3" && requested.name == "material3") {
            useVersion("1.4.0-alpha16")
        }
        // YukiHook 的 android-bom 会把 androidx.core 拉到 1.19.0（要求 AGP 9.1.0）、
        // 把 androidx.activity 拉到 1.13.0（其 ComponentActivity 引用 core 1.16+ 才有的
        // PictureInPictureProvider）。项目钉在 AGP 8.13.0 / Android 11，锁回已长期验证的
        // core 1.15.0 + activity 1.10.1 组合。
        if (requested.group == "androidx.core" &&
            (requested.name == "core" || requested.name == "core-ktx")
        ) {
            useVersion("1.15.0")
        }
        if (requested.group == "androidx.activity" &&
            (requested.name == "activity" || requested.name == "activity-ktx" ||
                requested.name == "activity-compose")
        ) {
            useVersion("1.10.1")
        }
    }
}

dependencies {
    // ===== YukiHook 1.5.2（libxposed 底座）=====
    // BOM 统一管理各模块版本，同时施加到 implementation 与 ksp configuration。
    val yukihookBom = platform("com.highcapable.yukihookapi:yukihook-bom:1.5.2")
    implementation(yukihookBom)
    ksp(yukihookBom)
    implementation("com.highcapable.yukihookapi:yukihook-core")
    ksp("com.highcapable.yukihookapi:yukihook-compiler")
    implementation("com.highcapable.yukihookapi:yukihook-runtime-libxposed")

    // LSPosed (libxposed) API 102 —— 仅编译期依赖，运行期由框架注入实现
    compileOnly("io.github.libxposed:api:102.0.0")
    //
    // 模块设置界面侧的框架服务桥接：判定「模块是否已激活」
    // （XposedServiceHelper 绑定成功 = 已激活）、读写远程偏好、请求热重载。
    //
    //  - 102.0.0 的 AAR 元数据声明 minCompileSdk=37，已通过 gradle.properties 里的
    //    android.experimental.disableCompileSdkChecks 关闭该元数据校验。
    //  - 102 的 POM 把 kotlin-stdlib 写死为 2.2.10（compile 作用域），与工程
    //    Kotlin 2.4.10 的元数据版本不一致，故显式 exclude。
    implementation("io.github.libxposed:service:102.0.0") {
        exclude(group = "org.jetbrains.kotlin", module = "kotlin-stdlib")
    }

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.0")
    // 首页「作用域完整性检测」回到前台时刷新（LifecycleResumeEffect）
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.0")
    implementation("androidx.activity:activity-compose:1.10.1")

    // 应用内语言切换（AppCompatDelegate.setApplicationLocales）
    implementation("androidx.appcompat:appcompat:1.7.1")

    // Jetpack Compose —— 不使用 compose-bom。
    //
    // 原因：compose-bom 对 material3 施加 `strictly 1.4.0` 约束，会把 alpha 版本
    // 强制解析回 1.4.0 正式版，而正式版把 MaterialExpressiveTheme / MotionScheme /
    // ExperimentalMaterial3ExpressiveApi 全部标为 internal，模块侧无法引用。
    val composeUi = "1.9.3"
    implementation("androidx.compose.material3:material3:1.4.0-alpha16")
    implementation("androidx.compose.ui:ui:$composeUi")
    implementation("androidx.compose.ui:ui-graphics:$composeUi")
    implementation("androidx.compose.ui:ui-tooling-preview:$composeUi")
    debugImplementation("androidx.compose.ui:ui-tooling:$composeUi")
    // M3E 几何形变图形：官方 LoadingIndicator 形状数据（IndeterminateIndicatorPolygons）
    // + RoundedPolygon / Morph / Cubic 都用它。版本锁定 1.0.1（与 CSE M3E 装饰组件一致）。
    implementation("androidx.graphics:graphics-shapes:1.0.1")

    // 取色引擎运行时依赖（vendored material-kolor 的 ktx/Color 需要 HSL/RGB/LAB 互转）
    implementation("com.github.ajalt.colormath:colormath-jvm:3.6.1") {
        exclude(group = "org.jetbrains.kotlin", module = "kotlin-stdlib")
    }

    testImplementation("junit:junit:4.13.2")
}

// ---------------------------------------------------------------------------
// 相对 CSE 剔除的依赖（为什么删、替代方案）：
//
//  · top.yukonga.miuix.kmp:miuix-blur-android —— 玻璃模糊，其 runtime shader 路径
//    最低要求 Android 13（API 33）。本模块 minSdk=30，直接删库；顶栏/底栏改为
//    **莫奈取色的不透明大色块**（见 ui/theme/BarSurface.kt）。
//  · com.github.skydoves:colorpicker-compose —— 自定义取色盘：曾为指纹 Ripple 页
//    照搬 CSE 的 HSV 对话框；相关动效移除后依赖一并移除。
//  · androidx.navigation:navigation-compose —— 本模块的二级页沿用 CSE 的
//    PanelActivity（独立 Activity）方案，不用应用内 NavHost。
//  · androidx.palette:palette-ktx —— 旧 HSV 取色器，已被 vendored material-kolor
//    + util/MonetColors 取代。
//  · project(":hidden-api") / project(":shell-stubs") —— AOSP 预测返回动画实现，
//    依赖 Android 14+ 的 BackAnimation 系统服务；Android 11 无对应对象，整块剔除。
// ---------------------------------------------------------------------------
