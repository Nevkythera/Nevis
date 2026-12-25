plugins {
    id("com.android.application") version "9.3.1" apply false
    // Kotlin 2.2.0 —— 与参考项目 MCGA 对齐。
    //
    // Kotlin 2.2 编译，其 metadata 二进制版本为 2.2.0；而 Kotlin 2.0.21 编译
    // 器只认 2.0.0，会直接报：
    //   "Module was compiled with an incompatible version of Kotlin.
    //    The binary version of its metadata is 2.2.0, expected version is 2.0.0."
    // 高版本编译器可向下读取低版本 metadata（material3 1.4.0-alpha16 等
    // 用 Kotlin 2.0 编译的库不受影响），因此升到 2.2.0 是最小改动方案。
    id("org.jetbrains.kotlin.android") version "2.4.10" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.10" apply false
    // YukiHook 编译器需要 KSP 处理 @YukiHookLibXposedEntry 入口注解。
    // KSP 版本跟随 Kotlin 大版本；当前仓库可用版本见下方实测。
    id("com.google.devtools.ksp") version "2.3.16" apply false
    // COUI 2.3.0 vendored KMP 模块所需插件（对齐 NevaX，版本由 version catalog 统一管理）。
    alias(libs.plugins.kotlin.multiplatform) apply false
}
