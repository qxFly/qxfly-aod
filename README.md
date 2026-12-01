# qxfly-aod

息屏歌词 —— 适配 `com.miui.aod`（息屏与锁屏编辑）的 LSPosed 模块。

- **歌词来源**：SuperLyric，需自行安装SuperLyric模块。
- **框架**：LSPosed API 101。
- **App 界面**：Kotlin + Jetpack Compose + MiuiX。
- **歌词渲染**：支持自定义歌词样式、字体、歌词背景、描边，自定义歌词布局位置。
- **妙享背屏歌词**（小米 17 系列）：系统音乐卡自动弹出 / 自绘浮层两条路线，
  与息屏共用同一套渲染。

## 构建

完整依赖准备与构建步骤见 **[BUILDING.md](BUILDING.md)**。

```powershell
# 1) 准备 .deps（Kotlin 2.4.21 + Compose/Miuix 依赖）
powershell -ExecutionPolicy Bypass -File .\tools\setup_deps.ps1

# 2) 构建（产物在 dist\）
powershell -ExecutionPolicy Bypass -File .\build.ps1

# 构建 + 安装（-Reboot 会在安装后重启设备）
powershell -ExecutionPolicy Bypass -File .\build.ps1 -Install -Reboot
```

需要自备 JDK 21 与 Android SDK（build-tools 37.0.0 / platform android-36），
可用 `QXFLY_JDK`、`QXFLY_BUILD_TOOLS`、`QXFLY_ANDROID_JAR` 指向本地安装。

## 目录

```
build.ps1        唯一构建入口（aapt2 / javac / kotlinc / d8 / zipalign / apksigner）
BUILDING.md      工具链准备与构建说明
module/          模块与 App 源码、打包脚本、签名密钥、JVM 单测
tools/           构建依赖脚本与小型预编译 API jar
dist/            构建产物（已忽略）
.deps/           本地工具链（已忽略，setup_deps.ps1 生成）
```

## 运行要求

- 已安装 LSPosed（API 101+），模块作用域包含 `com.android.systemui`
- 歌词来源：安装并启用 SuperLyric
- 适配 HyperOS 的息屏显示（`com.miui.aod`）
