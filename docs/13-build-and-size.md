# 13 构建与体积

## 1. 工具链

版本全部固定在 `gradle/libs.versions.toml`、`native/zygisk/rust-toolchain.toml`、`ui/web/package-lock.json` 与 `native/third_party.lock.json`。2026 年 12 月的版本表：

| 项 | 版本 |
|---|---|
| Gradle 运行环境 | JDK 21 |
| Gradle | 9.8.2（wrapper） |
| AGP | 9.1.1 |
| Kotlin | 2.4.21 |
| KSP | 2.3.14 |
| compileSdk / targetSdk | 37（跟随当前稳定 SDK 调整） |
| minSdk | 27 |
| NDK | 29.0.14206865（r29 正式版） |
| CMake（编译三方 C/C++） | 4.1.2 |
| Rust | 1.101.0，`rust-toolchain.toml` 固定 |
| Node | LTS，npm 锁文件 |
| DexKit | 2.3.0 |
| Silk-Codec-Android | 1.0.6 |
| Xposed API | 82（compileOnly） |
| libxposed API | 102.0.0（compileOnly） |
| libxposed service | 102.0.0 |

仓库：`google()`、`mavenCentral()`，只对 `de.robv.android.xposed` 组开放的 `https://api.xposed.info/`，以及只对 `Silk-Codec-Android` 开放的 `https://jitpack.io`。`settings.gradle.kts` 设置 `RepositoriesMode.FAIL_ON_PROJECT_REPOS`。

## 2. 依赖策略

| 类别 | 允许 |
|---|---|
| 运行时（进入 APK） | Kotlin 标准库；DexKit（含 `libdexkit.so`）；Silk-Codec-Android（含 `libsilk_codec.so`，只有“评论区发语音替换”使用）；libxposed service（含 interface；仅 `:app`，模块自身 App 用它读取激活状态，不在抖音里使用） |
| compileOnly | Xposed API 82 与 libxposed API 102（仅 `:core:loader`）；`org.json:json`（纯 JVM 模块编译用，运行时由 Android 提供） |
| 构建期 | KSP API；Rust 工具链；Node 与 Vite 工具链 |
| 测试 | JUnit；`com.vaadin.external.google:android-json`（与 Android 行为一致的 org.json，用于 JVM 测试）；`symbol-processing-aa-embeddable` 与 `symbol-processing-common-deps`（KSP 夹具测试） |
| 网页运行时（进入网页包） | `react`、`react-dom` |
| 原生 | Rust：`jni-sys`、`libc`；C/C++：LSPlant、DexBuilder、Dobby、xDL |

**明确禁止**进入 APK：AndroidX 运行时库（appcompat、core、activity、fragment、lifecycle、compose）、Material、kotlinx-coroutines、kotlinx-serialization、OkHttp、Gson / Moshi / Jackson、protobuf-java / protobuf-lite、MMKV / FastKV、QuickJS、EzXHelper / YukiHookAPI / KavaRef、HiddenApiBypass。

新增任何运行时依赖：在本表登记，并在同一次提交中附上 `apkSizeReport` 的前后对比。

libxposed service 经 R8 后在 dex 中约占 5 KB（未压缩，`apkanalyzer dex packages` 的读数），整个 dex 为 987 KB。

## 3. 体积措施

`:app` 的关键配置（示意）：

```kotlin
android {
    namespace = "io.github.nuke.oss"
    defaultConfig {
        applicationId = "io.github.nuke.oss"
        minSdk = 27
        ndk { abiFilters += "arm64-v8a" }
    }
    androidResources {
        localeFilters += listOf("zh", "b+zh+Hant")  // values/（英文）总是保留
        additionalParameters += listOf("--allow-reserved-package-id", "--package-id", "0x79")
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    packaging {
        resources.excludes += listOf(
            "META-INF/*.version", "META-INF/**/*.kotlin_module",
            "kotlin/**", "DebugProbesKt.bin", "**/*.kotlin_builtins",
        )
    }
    dependenciesInfo { includeInApk = false; includeInBundle = false }
}

kotlin {
    compilerOptions {
        freeCompilerArgs.addAll("-Xno-param-assertions", "-Xno-call-assertions", "-Xno-receiver-assertions")
    }
}
```

R8 规则在 `app/proguard-rules.pro`（每条的理由写在文件里），只保留框架、反射和原生代码按名字查找的入口。其余类改名并移入 `nk` 包，`Log.v`、`Log.d` 被删除。

堆栈保留行号，源文件名统一换成 `nk`。每次 `assembleRelease` 把 mapping 存为 `mapping/<build id>.txt.gz`（不提交）；build id 写在日志与诊断报告里，用它找到对应的 mapping，再用 Android SDK 的 `retrace` 还原堆栈。发布时要保存好这个文件，丢了就无法还原。

注册表、编解码器、Schema 都是 KSP 生成的直接引用，没有反射查找，所以不需要为它们写 keep 规则。

其它措施：

- 只打包 `arm64-v8a`。
- 不用 AndroidX 与 Compose；界面是 WebView + 单文件网页。
- 图标用矢量图，或在需要位图时用 WebP。
- 字符串只有三种语言（`localeFilters` 防止依赖带入其它语言）。
- `.so` 不压缩、16 KiB 对齐（AGP 的默认值），可以直接从 APK 内加载。压缩后 APK 更小，但 XP 模式下宿主加载原生库就依赖框架给出的解压路径；在三种加载方式下实测 DexKit 的加载之前不改（Q4）。

## 4. 体积预算与报告

- `:app:apkSizeReport` 拆分统计发布 APK 的各组成部分（压缩后与未压缩）：全部 dex、`libdexkit.so`、`zygisk/`、`assets/webui`、`resources.arsc`、`res/`、其它。输出 `app/build/reports/apk-size.json` 与一份 Markdown 摘要。
- 仓库根目录的 `size-budget.json` 记录每一部分的上限。以实测值加 5% 作为预算；迁移功能时随之调整。
- `checkApkSize`（`check` 的一部分）超预算即失败。提高预算必须在同一次提交里修改 `size-budget.json` 并写明原因。
- 网页包的 gzip 大小单独记录；以后如果考虑改用 `preact/compat` 别名，以它为基线。

## 5. 检查任务

| 任务 | 内容 |
|---|---|
| KSP 编译期校验 | ID 唯一、依赖存在且无环、契约与处理器一一对应（见 [02](02-project-structure.md#4-ksp-生成物与跨模块聚合)） |
| `checkBoundaries` | 模块依赖符合规则表；源码 import 不越界（见 02） |
| `checkStrings` | 各语言键一致、占位符一致、派生键齐全、无硬编码中文（见 [03](03-i18n.md#9-校验checkstrings)） |
| `checkApkContents` | 入口类在 dex 中；`java_init.list`、`scope.list`、`xposedscope`、根目录 `module.prop` 与 `HostScope` 和版本号一致；Magisk 安装文件齐全；`.so` 存在且 16 KiB 对齐；没有抖音的类、框架 API 类、被禁止的依赖与 Kotlin 残留资源 |
| `checkApkSize` | 体积预算 |
| `:ui:typecheckWebUi` | `tsc --noEmit` |
| `:app:testNative`、`:app:buildNative` | `cargo test`、`cargo clippy -D warnings`；导出符号、动态依赖与对齐检查 |
| `:app:checkSignatureGuard` | 发布 APK 能通过自己的签名校验，被改动的副本不能（见 [04](04-loaders.md#9-签名校验)） |
| `:app:checkInstaller` | `tools/check_zygisk_installer.py`：在临时目录模拟 Magisk 安装 |

## 6. 常用命令

```bash
./gradlew :app:assembleDebug                              # 调试 APK，含三种入口
./gradlew :app:assembleDebug -Pnuke.webui.skip=true     # 没有 Node 时只构建 Kotlin 部分
./gradlew :app:assembleRelease                            # 需要本项目的签名密钥
./gradlew check                                           # 单元测试与全部检查
./gradlew :app:apkSizeReport
python3 tools/build_native.py --export-relink <目录>        # LGPL 重链接材料，随发布附上
python3 tools/check_zygisk_installer.py app/build/outputs/apk/release/app-release.apk
```

签名信息放在 `local.properties` 或环境变量中，不提交。没有签名配置时只有调试版：release 变体不存在，`check` 也不运行针对发布 APK 的检查。发布版本始终使用同一证书签名，否则用户无法覆盖升级，模块也会拒绝运行。

`.gitignore` 至少包含：`local.properties`、`build/`、`.gradle/`、`ui/web/node_modules/`、`ui/web/dist/`、`artifacts/`。

## 7. 测试分层

| 层 | 内容 | 运行环境 |
|---|---|---|
| JVM 单元测试 | `:core:runtime`（Hook 调度语义，用假后端）、`:capability:runtime`（拦截器、权限、超时、取消）、`:mcp`（协议、鉴权、HTTP 边界）、编解码往返 | 开发机 / CI |
| KSP 测试 | 用真实编译夹具验证生成物与错误信息 | 开发机 / CI |
| 加载器冒烟 | 每种加载方式在可控测试应用上的 Hook 语义 | 真机 |
| 端到端 | 在真实抖音上验证首批能力、功能、配置界面与 MCP | 真机 |
| 网页 | 类型检查；Bridge 客户端单元测试 | 开发机 / CI |
| 原生 | `cargo test`（载荷读取与校验逻辑）；安装脚本模拟 | 开发机 / CI |

不使用 Robolectric：需要 Android 的逻辑尽量放进纯 JVM 模块测试，其余在设备上测。
