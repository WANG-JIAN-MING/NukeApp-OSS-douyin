<p align="center"><img src=".github/icon.svg" width="128" alt="NukeApp-OSS"></p>

<p align="center">
  <a href="https://github.com/dartcv/NukeApp-OSS/stargazers"><img alt="Stars" src="https://img.shields.io/github/stars/dartcv/NukeApp-OSS?style=flat-square&logo=github" /></a>
  <a href="https://github.com/dartcv/NukeApp-OSS/actions/workflows/ci.yml"><img alt="CI" src="https://img.shields.io/github/actions/workflow/status/dartcv/NukeApp-OSS/ci.yml?branch=dev&style=flat-square&label=CI" /></a>
  <a href="https://developer.android.com/"><img alt="Android" src="https://img.shields.io/badge/Android-arm64--v8a-3DDC84?style=flat-square&logo=android&logoColor=white" /></a>
</p>

# NukeApp-OSS

NukeApp-OSS 是给**抖音**（`com.ss.android.ugc.aweme`）用的 Xposed / Zygisk 模块。装好以后，抖音的设置页里会多出一行「NukeApp-OSS」，点进去是一百多项功能开关。

> **这个分支是重写版，还没有在真机上测试过。** 旧版的功能都已搬到新的架构上，脚本功能和免 root 修补器 NukePatcher 除外，这两样不再提供。日常使用请先用 [`dev` 分支](https://github.com/dartcv/NukeApp-OSS/tree/dev)的版本；愿意帮忙测试的话，按[测试清单](docs/testing-phase1.md)来。新版不读取旧版的配置。

## 能做什么

功能按分类列出，只有「禁用双击点赞」默认开启，用哪个开哪个。第一次打开时可以选一组推荐的功能。

| 分区 | 分类 |
| --- | --- |
| 视频 | 推荐流、播放控制、画质与缓存、视频页面、手势与操作、弹幕、广告 |
| 社交 | 评论、消息、聊天玩法、分享与转发、个人主页、隐私 |
| 应用 | 布局与显示、使用时长、其他 |

举几个例子：视频无水印保存、跳过开屏广告、自定义播放倍速、按关键词屏蔽评论、阻止消息撤回、不上报已读状态、自动续火花、把视频分享给一组好友。每一项都有一句说明，大多数开关后立即生效。

此外还有：

- **诊断**：每个不可用的功能都说得出原因，可以导出不含个人信息的报告；连续启动失败时自动进入安全模式。
- **设备检测**：看看这台手机和抖音进程有没有 root、注入、调试等痕迹，只显示，不上传。
- **MCP 服务**（默认关闭）：让 AI 工具读取好友和群聊、发文字和图片、领取火花、喂宠物、发送原始请求，按令牌分权限。
- **外观**：深浅主题、强调色、自定义背景图片，界面有简体中文、繁體中文和英文。

## 需要什么

- Android 8.1（API 27）及以上，`arm64-v8a` 设备。
- 抖音（不含极速版与国际版 TikTok）。
- 下面两种环境之一。功能一样，区别只是模块怎么进入抖音：

| 方式 | 要求 |
| --- | --- |
| Xposed | 支持经典 Xposed（API 82）或现代 libxposed（API 102）的框架，例如 LSPosed |
| Zygisk | Magisk、KernelSU 或 APatch，并开启 Zygisk |

两种都启用也没关系：同一个进程里只有最先到达的入口生效。

## 安装

### Xposed

1. 安装 APK，在框架里启用 NukeApp-OSS，作用域选抖音。
2. 强行停止抖音，再重新打开。

打开 NukeApp-OSS 这个应用可以看到模块有没有激活。它的桌面图标可以隐藏，之后从框架的模块页打开。

### Zygisk

1. 把同一个 APK 改名为 `.zip`，或在模块应用里导出「Zygisk安装包」。不需要另外安装 APK。
2. 在 root 管理器里从本地安装这个 zip。
3. 确认 Zygisk 已开启，并且抖音**不在**排除列表（DenyList）里。
4. 重启手机。

## 使用

1. 打开抖音，进入设置，点靠近顶部的「NukeApp-OSS」。
2. 按分类找到想要的功能，打开开关。带选项的功能点进去设置。
3. 标着「重启抖音后生效」的改动，在「诊断」页点「重启抖音」即可；退出设置时也会询问。

第一次启动或抖音更新之后，模块会在后台查找所需的代码，完成时弹窗说明结果。

## 出问题时

**抖音里没有「NukeApp-OSS」这一行**

- 先试备用入口：在模块应用里点「在抖音中打开设置」，或者在电脑上执行：

  ```bash
  adb shell am force-stop com.ss.android.ugc.aweme
  adb shell am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER \
    -p com.ss.android.ugc.aweme --ez io.github.nuke.oss.open_settings true
  ```

  能打开的话，到「诊断」页看失败记录并导出诊断报告。
- Xposed：检查作用域里勾了抖音，并且强行停止过抖音。
- Zygisk：检查 Zygisk 是否开启、模块是否启用、抖音是不是在排除列表里、有没有重启手机。启动记录在抖音数据目录的 `cache/nuke-zygisk.txt`（需要 root），日志用 `adb logcat -d -s 'NukeApp-OSS/Zygisk'` 看。

**某个功能显示已锁定**：点开它可以看到原因。抖音更新后，功能依赖的内部代码可能变了，需要等模块跟进。

**抖音反复闪退**：连续几次启动失败后模块会自动进入安全模式，只留配置界面。也可以在首页手动打开安全模式。

## 构建

需要 JDK 21、Node LTS、Python 3 与 Android SDK（在 `local.properties` 中写 `sdk.dir=…`），SDK 里要有 `ndk;29.0.14206865` 与 `cmake;4.1.2`，还需要 Rust 1.101.0 和它的 `aarch64-linux-android` 目标（cargo 不在 `PATH` 时写 `cargo.dir=…`）。第一次构建会从 GitHub 拉取三方源码。

```bash
./gradlew :app:assembleDebug      # 调试 APK
./gradlew check                   # 单元测试与全部检查
./gradlew :app:assembleRelease    # 发布 APK，需要签名配置
./gradlew :app:apkSizeReport      # 体积报告
```

发布版在运行时校验自己的签名，所以只有本项目的密钥能打出可用的发布包；其他人请用调试版，它不校验。发布签名写在 `local.properties` 的 `signing.storeFile`、`signing.storePassword`、`signing.keyAlias`、`signing.keyPassword`，或环境变量 `NUKE_SIGNING_STORE_FILE`、`NUKE_SIGNING_STORE_PASSWORD`、`NUKE_SIGNING_KEY_ALIAS`、`NUKE_SIGNING_KEY_PASSWORD`，四项要么全写，要么都不写。

代码怎么组织、怎么加功能，从[设计文档](docs/README.md)开始看，其中 [14 概念与写法](docs/14-concepts.md)最适合先读。

## 许可证

[MIT](LICENSE)，版权归 dartcv，见 [NOTICE](NOTICE)。

模块的原生库静态链接了 LSPlant 和 DexBuilder（LGPL-3.0）。按 LGPL 的要求，你可以替换这两个库并重新链接：`python3 tools/build_native.py --export-relink <目录>` 会导出所需的目标文件和脚本。全部第三方组件的许可全文在模块的「关于 → 开源许可」里。

## 免责声明

本项目与抖音、字节跳动没有任何关联，也未获其认可。修改应用可能违反其服务条款，请只在自己的设备上、自担风险使用。

## 致谢

- 界面与设计：[QAuxiliary](https://github.com/cinit/QAuxiliary)（cinit）、[Phosphor Icons](https://github.com/phosphor-icons/core)。
- 注入与 Hook：[LSPlant](https://github.com/LSPosed/LSPlant) 和 [DexBuilder](https://github.com/LSPosed/DexBuilder)（LSPosed）、[Dobby](https://github.com/jmpews/Dobby)（jmpews）、[xDL](https://github.com/hexhacking/xDL)（hexhacking）、[Zygisk 示例模块](https://github.com/topjohnwu/zygisk-module-sample)的 API 头文件（topjohnwu）、Xposed API 与 libxposed。
- 查找：[DexKit](https://github.com/LuckyPray/DexKit)（LuckyPray）。
- 语音：[Silk-Codec-Android](https://github.com/YunJavaPro/Silk-Codec-Android)（YunJavaPro）。
- 配置界面：[React](https://github.com/facebook/react)。

## Star History

[![Star History Chart](https://api.star-history.com/svg?repos=dartcv/NukeApp-OSS&type=Date)](https://star-history.com/#dartcv/NukeApp-OSS&Date)
