# Nevis · OnyxUI 增强模块

> 一个针对 OnyxUI 最终版本的 Xposed 增强模块，基于现代 **libxposed API 102** 构建。

Nevis 面向 Android 11（API 30）的类原生 ROM（如 crDroid / OnyxUI），对**系统界面（SystemUI）、桌面（Launcher3）、设置、时钟、Framework** 等多个进程进行深度定制，提供取色、动画、图标、状态栏、锁屏等大量可配置项。所有功能均为开关式，默认关闭，关闭时零侵入。

---

## 主要功能

模块按作用进程分为若干作用域（见 `scope.list`：`com.android.systemui`、`com.android.launcher3`、`com.android.settings`、`com.android.deskclock`、`system`）。

### 桌面（Launcher3）
- **图标增强**：图标填充方式、背景色模式、图标尺寸/缩放、Legacy 图标适配。
- **动画调节**：应用启动 / 退出 / 一般三组过渡动画，支持自定义贝塞尔曲线初末曲度、弹簧刚度阻尼、速度倍率；息屏/亮屏解锁动画独立配置。
- **最近任务**：划卡结束进程（应用白名单）、卡片行为定制。
- **手势与旋转**：屏幕旋转动画、抽屉/状态切换手势优化。

### 系统界面（SystemUI）
- **莫奈取色（Monet）**：下拉快捷开关（QS）磁贴、详情卡片、充电信息、状态栏图标的取色与配色。
- **状态栏**：居中图标、深色图标模式、亮度条样式。
- **锁屏 / 解锁**：时钟样式、锁屏遮罩、息屏/亮屏解锁动画。
- **QS 细节**：磁贴详情卡片重绘、QS 背景遮罩、模糊效果。
- **杂项**：全屏手势栏、免打扰、隐藏标志位等修复与增强。

### Framework / 设置 / 时钟
- **禁用 FLAG_SECURE**：允许在标记为隐私的界面截图/录屏，并关闭 Android 14+ 截图检测、Android 15+ 录屏检测（照搬 LSPosed/DisableFlagSecure 的 AOSP 实现，仅保留类原生分支）。
- **全屏沉浸修复**：hook `forcesImmersive`，修复全屏状态下状态栏/导航栏异常折叠的问题（`fix_fullscreen_collapse_bars`）。
- 设置主页入口定制、桌面时钟（DeskClock）增强。

> 模块内置应用本体提供图形化设置界面，含 20+ 个设置页、近 300 个配置项，支持搜索、草稿编辑、作用域确认后统一生效。

---

## 环境要求

- **Android 11（API 30）** 的类原生 ROM，OnyxUI 版本建议 `v1.10.25+`
- **LSPosed**（或兼容 libxposed API 102 的框架），`minApiVersion=102`
- 已获取 Root 权限

---

## 安装与使用

1. 安装模块 APK，并在 LSPosed 中**启用模块**。
2. 在 LSPosed 的模块作用域中勾选需要生效的应用（一般勾选：系统界面、桌面 Launcher3、设置、时钟、系统框架 `system`）。
3. 打开 Nevis 应用，在图形界面中按需开启功能、调整参数。
4. 部分作用于桌面的改动需经「待应用改动」确认并**重启桌面 / 重启设备**后生效；取色、动画数值类改动通常可热重载立即生效。
5. 所有功能默认关闭，关闭即恢复系统原生行为。

---

## 从源码编译

```bash
git clone https://github.com/Nevkythera/Nevis.git
cd Nevis
./gradlew assembleRelease
```

项目使用 Android Gradle Plugin + Kotlin（Compose / Material 3），`compileSdk 36`，`minSdk / targetSdk 30`。

**关于签名：** 出于安全考虑，签名密钥与口令**不包含在本仓库中**。Release 构建通过以下环境变量注入（未设置时使用空占位，仅能产出未正确签名的包）：

| 环境变量 | 说明 |
|---|---|
| `NEVIS_KEYSTORE` | keystore 文件路径 |
| `NEVIS_STORE_PASSWORD` | keystore 口令 |
| `NEVIS_KEY_ALIAS` | 密钥别名 |
| `NEVIS_KEY_PASSWORD` | 密钥口令 |

例如：

```bash
NEVIS_KEYSTORE=/path/to/key.jks \
NEVIS_STORE_PASSWORD=xxx \
NEVIS_KEY_ALIAS=release \
NEVIS_KEY_PASSWORD=xxx \
./gradlew assembleRelease
```

Debug 构建无需签名凭据。

---

## 版权声明

应用图标中的人物形象（`ic_main_person`，含其像素画素材）的**著作权归 Nevkythera 所有**。未经授权，不得将该人物形象单独提取、复制或用于其他用途。

（虽然应该没人在意这个，因为实在是太潦草了XD）

---

## 许可证

本项目采用 **GNU General Public License v3.0 (GPL-3.0)** 开源，详见 [LICENSE](LICENSE)。

你可以自由使用、修改和分发，但派生项目同样必须以 GPL-3.0 开源，并保留版权与许可声明。
