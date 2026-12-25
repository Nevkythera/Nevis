# libxposed API 102 —— 模块混淆规则
#
# 与 CSE 的区别：Nevis 不再内置 :hidden-api / :shell-stubs（AOSP 预测返回动画
# 依赖 Android 14+ 的 BackAnimation 系统服务，在 Android 11 目标上无对应对象），
# 因此删掉了原先那批 `-dontwarn android.view.** / android.window.** /
# com.android.wm.shell.** / com.nevkythera.cse.back.**` 的静音规则 ——
# 它们在新模块里只会掩盖真实的缺失类告警。

# 保留继承 XposedModule 的入口类及其 public 构造（框架通过反射实例化）。
# 允许混淆（allowobfuscation）：入口类名无需稳定，因为下面的
# -adaptresourcefilecontents 会把 java_init.list 里的名字同步改写成混淆后的名字。
-keep,allowoptimization,allowobfuscation public class * extends io.github.libxposed.api.XposedModule {
    public <init>(...);
}

# libxposed 注解不产生警告
-dontwarn io.github.libxposed.annotation.**

# FrameworkLogBridge 反射调用 YukiHookBridge.log(...) 写 LSPosed 模块日志，
# 必须钉住 YukiHook runtime 的 public 成员，避免 R8 混淆/裁剪导致反射失效。
-keep class com.highcapable.yukihookapi.runtime.** { public *; }
-keep class io.github.libxposed.api.** { public *; }

# 入口类被混淆后，自动重写 java_init.list 中的类名（LSPosed 靠这个文件找入口）
-adaptresourcefilecontents META-INF/xposed/java_init.list

# ------------------------------------------------------------------
# ★ Android 组件：生命周期方法由框架反射调用，R8 在代码里看不到调用者。
#
#   只靠 aapt_rules.txt 里的 `-keep class MainActivity { <init>(); }`
#   是**不够的** —— 它只钉住构造方法，`onCreate` 没有任何显式调用者，
#   会被整条裁掉，进而让 setContent → MainScreen → MaterialTheme 这条
#   调用链整体失联（表现为 release 包一启动就 NoClassDefFoundError）。
# ------------------------------------------------------------------
-keepclassmembers class * extends android.app.Activity {
    public void onCreate(android.os.Bundle);
    public void onStart();
    public void onResume();
    public void onPause();
    public void onStop();
    public void onDestroy();
    public void onConfigurationChanged(android.content.res.Configuration);
}

# ------------------------------------------------------------------
# ★ 本模块自身的全部代码：总共百来个文件，全部保留对体积几乎无影响，
#   却能彻底避免「界面上的 composable 被 R8 判为不可达」这类问题。
# ------------------------------------------------------------------
-keep class com.Nevkythera.OnyxUIEnhance.Nevis.** { *; }

# ------------------------------------------------------------------
# ★ Compose / Material3：material3 带的是 `-keepclassmembers,allowshrinking`
#   规则，仍允许裁剪；而 `MaterialTheme` 这类 object 单例只有 Compose
#   运行时间接访问，R8 的调用图补不全就会把 INSTANCE 字段裁掉。
#   显式兜底，只钉这几个被界面直接引用的入口。
# ------------------------------------------------------------------
-keepclassmembers class androidx.compose.material3.MaterialTheme { *; }
-keepclassmembers class androidx.compose.material3.MaterialExpressiveThemeKt { *; }
-keepclassmembers class androidx.compose.material3.NavigationBarKt { *; }
-keepclassmembers class androidx.compose.material3.SurfaceKt { *; }
-keepclassmembers class androidx.compose.material3.TextKt { *; }
-keepclassmembers class androidx.compose.material3.IconKt { *; }
-keep,allowshrinking class * extends androidx.compose.ui.node.ModifierNodeElement
-keep class androidx.compose.runtime.Composer
-keep class androidx.compose.runtime.ComposerKt { *; }
# ★ QSStyleHooks 在 SystemUI 宿主内通过反射写入 ViewTree Owner：
#   AndroidComposeView.onAttachedToWindow 强校验这两个 Owner 非空，若 R8 裁掉 set()
#   会导致 SystemUI 主线程崩溃重启。
-keep class androidx.lifecycle.ViewTreeLifecycleOwner { public *; }
-keep class androidx.savedstate.ViewTreeSavedStateRegistryOwner { public *; }
# QSStyleHooks 在 HostOwners 初始化时反射置位 SavedStateRegistryImpl.isRestored，
# 避免 Recreator 在 ON_CREATE 时先于 performRestore 调用 consumeRestoredStateForKey。
-keep class androidx.savedstate.internal.SavedStateRegistryImpl { *; }
-keep class androidx.savedstate.SavedStateRegistry { public *; }

# ------------------------------------------------------------------
# ★ 序列化与 Kotlin 元数据保留（对齐 NevaX，修复启动闪退）
#
#   背景：AGP 9.3.1 内置 R8 报 "error when parsing kotlin metadata"
#   （R8 版本解析不了 Kotlin 2.4.10 的新 metadata）。Navigation3 的
#   `@Serializable sealed interface Route : NavKey` 依赖运行时可见的注解与
#   生成的 $serializer；若注解/内部类/Signature 属性被剥离或 serializer 的
#   工厂被优化掉，首帧创建 Route.Home / 恢复 backStack 时找不到 serializer，
#   直接 NoClassDefFoundError 闪退。NevaX 同工具链能跑，正是靠下面这组规则。
# ------------------------------------------------------------------
# 保留运行时可见注解与泛型/内部类签名（kotlinx.serialization 靠它识别 sealed 子类型）
-keepattributes *Annotation*, InnerClasses, Signature, Exceptions, RuntimeVisibleAnnotations, RuntimeInvisibleAnnotations

# 保留所有 @Serializable 生成的 serializer（含 companion 里的 KSerializer 工厂）
-keep,includedescriptorclasses class **$$serializer { *; }
-keepclassmembers class kotlinx.serialization.Serializable {
    *** INSTANCE;
}
-keepclassmembers class **$$serializer {
    *** INSTANCE;
    public <init>(...);
}

# Navigation3 的 Route 身份跨 backStack 保存/恢复必须稳定：保留名字与全部成员
-keepnames class com.Nevkythera.OnyxUIEnhance.Nevis.ui.Route**
-keep,includedescriptorclasses class com.Nevkythera.OnyxUIEnhance.Nevis.ui.Route** { *; }

# kotlinx.serialization 框架自身
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-dontwarn kotlinx.serialization.**
-dontwarn kotlinx.coroutines.**
