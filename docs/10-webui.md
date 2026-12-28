# 10 配置界面

## 1. 定位

配置界面用 React 编写，运行在 **抖音进程内**的 WebView 里。放在抖音内是因为配置、诊断记录、查询缓存都存放在抖音的数据目录，而且 Zygisk 模式下不一定安装了模块 APK。

配置界面本身是能力层的一个调用方：它读写配置、查看诊断、调试能力，全部通过 Bridge 调用能力与管理端点，不直接接触 Kotlin 内部对象。

## 2. 入口与容器

**入口**：系统功能 `system.settings_entry`（位于 `:ui`）在抖音设置页加一行"NukeApp-OSS"。

- 主入口：设置页（`DouYinSettingNewVersionActivity` 或 `SettingNewVersionActivity`）显示时，在它的列表第二位加一组，里面是用抖音自己的行控件 `CommonItemView` 做的一行。列表按视图结构查找，不依赖任何查询，所以不用等扫描；结构不符时不加，写一条失败记录，只留备用入口。**待真机验证**。
- 备用入口：不依赖任何查询，只依赖 Android 框架类。模块经 `Instrumentation.callActivityOnCreate` 与 `callActivityOnNewIntent` 观察宿主的所有 Activity，发现 Intent 带有 extra `io.github.nuke.oss.open_settings=true` 时，在下一个恢复到前台的 Activity 上打开配置界面（抖音已在运行时 extra 会走 `onNewIntent`）。触发方式有两种：模块自身 App 里的"在抖音中打开设置"按钮（用抖音的启动 Intent 加上该 extra，模块清单需用 `<queries>` 声明抖音包名）；没有安装 APK 的 Zygisk 用户执行 `adb shell am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -p com.ss.android.ugc.aweme --ez io.github.nuke.oss.open_settings true`。这样即使查询全部失败，用户仍能打开诊断页。
- 打开设置不改变任何配置，所以不校验是谁发出的 Intent。

**容器**：点击入口后，在当前 Activity 上打开全屏 `Dialog`，内含一个 WebView。

- 不需要声明 Activity，不需要 Instrumentation Hook，三种加载方式都可用。
- 返回键交给页面：Bridge 发出 `ui.back` 通知，React 先处理页面内返回，已在首页时关闭 Dialog。
- 以后若需要文件选择器等依赖 Activity 结果的能力，再换成寄生 Activity。

## 3. 技术栈与体积

| 项 | 选择 |
|---|---|
| 框架 | React 19 + TypeScript |
| 构建 | Vite，用 `vite-plugin-singlefile` 把 JS 和 CSS 内联成一个 `index.html` |
| 路由 | 不用路由库，页面状态自己管理 |
| 状态 | React Context + `useSyncExternalStore`，不用状态库 |
| 样式 | 自带的组件库 `src/nukeui/`（见第 7 节），手写 CSS + CSS 变量，不用第三方 UI 组件库或 CSS 框架 |
| 图标 | 用到的 Phosphor Icons（MIT）以内联 SVG 路径放在 `src/nukeui/Icon.tsx`，不用图标字体 |
| 国际化 | 不用 i18n 库，字符串来自 Android 资源（见 [03](03-i18n.md#7-react-页面取字符串)） |

- 构建产物的 gzip 大小由 CI 跟踪并有预算（见 [13](13-build-and-size.md#4-体积预算与报告)）。React 与 ReactDOM 是产物中最大的部分。
- 已决定保持 React，发布构建不把 `react`、`react-dom` 别名为 `preact/compat`。以后体积吃紧时，只改打包配置即可切换（gzip 后约省 40–50 KiB），代价是只能用两者都支持的 API。

## 4. 构建流水线

```text
ui/web/src/**  ─┐
keys.gen.ts  ───┼─ npm ci && npm run build（Vite）─▶ ui/web/dist/index.html
package-lock ───┘                                         │
                         :ui:bundleWebUi 复制 ◀────────────┘
                                 ▼
          ui/build/generated/webui/assets/webui/index.html（作为 :ui 的 assets 源目录）
```

- `:ui:bundleWebUi` 是带输入输出声明的 Gradle 任务，源码不变时不重新构建。
- 完整构建需要 Node LTS 与 npm。只改 Kotlin 时可以用 `-Pnuke.webui.skip=true`，打包一个占位页面。
- 构建产物不提交到仓库。

## 5. Bridge 协议

页面与 Kotlin 之间用 JSON-RPC 2.0，与 MCP 保持一致：

- 页面 → Kotlin：WebView 上注册的 `@JavascriptInterface` 对象只有一个方法 `postMessage(json: String)`。
- Kotlin → 页面：`evaluateJavascript("window.__nukeBridge.receive(<json>)")`，用于返回结果和推送通知。
- 所有调用都是异步的，Kotlin 侧在工作线程处理，不阻塞 WebView 线程。管理端点和能力各用一个线程：能力可能要等抖音的服务器，不能让其它操作排在它后面。
- 页面等 15 秒没有结果就报 `TIMEOUT`；`protocol.im_send` 和 `pet.get` 等得更久，比能力自己的时限略长（`client.ts` 的 `SLOW`）。

| 方法 | 说明 |
|---|---|
| `ui.init` | 返回语言、字符串表、主题、窗口边距、构建信息、加载方式信息 |
| `ui.close` | 关闭配置界面 |
| `ui.haptic` | 手机轻微振动一下（`{toggle}` 区分点击与开关）。这是通知，没有返回值；与 `ui.close` 一样在 Bridge 线程上立即处理，不排队等工作线程 |
| `ui.toast` | 用抖音的 Toast 显示一条消息（参数是字符串键） |
| `ui.pickPicture` | 打开系统的图片选择，`{side}` 是最大边长（像素）。立即返回，结果由通知 `ui.picturePicked` 送来：`{data}` 是 `data:` 地址，`{error}` 是原因，都没有表示用户没选。选图可能超过调用的 15 秒时限，所以不用返回值 |
| `ui.restart` | 重启抖音（所有进程）。先清除启动标记，这次退出不算启动崩溃。成功后页面随进程一起消失；三秒后页面还在，就提示没有重启 |
| `cap.list` | 能力与管理端点目录（含可用性与锁定原因链），按调用方过滤 |
| `cap.call` | `{id, input}` → 结果。`id` 是管理端点或任何能力，后者的调用方身份为 `Caller.WebUi` |

管理操作（功能开关、配置读写、诊断、重新扫描、MCP 令牌）都是 `module.*` 能力，统一走 `cap.call`，Bridge 不为它们单独加方法。

Kotlin 推送的通知：`ui.back`、`ui.picturePicked`、`ui.themeChanged`、`ui.insetsChanged`、`i18n.changed`、`config.changed`、`queries.changed`（扫描进度与结果）、`status.changed`（只在模块自身 App 中）。

## 6. 页面

| 页面 | 内容 |
|---|---|
| 首页 | 搜索功能；当前账号的资料卡（头像、昵称、用户 ID，点用户 ID 复制）；安全模式开关；按分区排列的功能分类；诊断、MCP、设置、配置备份（导出与导入）、关于的入口 |
| 分类 | 该分类的功能：开关、锁定标记、"重启后生效"标记，开发者模式下显示功能 ID。点开有选项的功能是选项对话框（按 Schema 通用渲染，一起保存），点开锁定的功能是原因链或失败记录。自己会做事的功能另有"运行记录"；喂小火人的食物从好友的小火人读取后选择；好友分组的头像由页面裁成 128 像素的小图，与选项一起保存 |
| 诊断 | 重新扫描与查询统计、重启抖音、诊断报告、设备检测的入口、清除模块数据、各状态的功能数量、失败记录（查看、清除即解锁）、失败的查询、不可用的能力 |
| MCP | 开关、监听地址与端口、令牌列表与作用域、每个 `DESTRUCTIVE` 能力的允许开关。审计目前只写日志 |
| 原始请求 | 开发者模式下才有入口。填命令、收件箱类型、可选的字段号和内容（JSON、Hex 或 Base64），经 `protocol.im_send` 发送；发送前显示大小和前 256 字节并确认，同一时间只有一个。响应可以按三种格式查看和复制。JSON 里超出 2^53 的整数由 `bytes.ts` 改写成 `{"$varint":"…"}`，不会被 JavaScript 舍入 |
| 设备检测 | 点首页的头像或从诊断页进入，内容见 [11 第 8 节](11-diagnostics.md#8-设备检测) |
| 设置 | 外观的入口；开发者模式 |
| 外观 | 主题（跟随系统 / 浅色 / 深色）、语言（跟随系统 / 简体中文 / 繁體中文 / English）、强调色、点击振动；背景图片及其模糊、压暗、卡片不透明度与卡片模糊 |
| 关于 | 模块、抖音、加载方式与框架的版本，宿主代码身份，Zygisk 启动记录，源代码与频道的链接（端点 `module.link.open` 只接受这两个名字，不接受网址）。从这里打开开源许可页：每个第三方组件一行，点开是许可全文 |

第一次打开配置界面时有一个欢迎对话框，可以选语言和一组要开启的功能（`Templates.kt`：基础、推荐，默认不开启）。模板里的功能不需要先设选项，不影响别人看到的内容，也不以用户的名义发送任何东西，由测试对照功能目录检查。应用模板只开启功能，不关闭也不改选项。关闭对话框后记下 `ui.welcomed`，不再询问。首次扫描完成的提示里也有“模块设置”按钮。

关闭配置界面时，如果这次打开后新增了需要重启才生效的更改（功能或安全模式），会先问一次是否重启抖音。打开之前就在等待重启的不算。

首页始终保留，其它页面直接替换它，没有过渡：新页面立即出现并像果冻一样抖一下（`Pages.tsx`，关键帧由两个不同步的弹簧算出），返回时首页同样抖一下。系统要求减少动画时不抖。点击时手机是否振动由“外观”里的设置决定，默认关闭，界面上的抖动与它无关。

资料卡来自 `module.account.get`，它只提供给页面，不提供给 MCP。内容取自抖音的账号服务（`AccountProxyService.userService()`）。头像只有网址，由模块在抖音进程里下载；页面的 CSP 不允许外部图片，头像以 `data:` URL 传入。这些内容不写入日志和诊断报告。

返回键依次关闭最上层的菜单、对话框、页面，清空搜索，最后关闭配置界面（`Store.pushLayer`）。

开源许可的清单与全文在 `src/licenses/`。`licenses.test.ts` 把清单与 `native/third_party.lock.json`、`Cargo.lock`、`package.json` 和版本目录比较，加了依赖却没列出时测试失败。DexKit 自带的第三方代码和传递依赖没有锁文件可比，升级 DexKit 时要人工核对。

按 Schema 生成表单的通用能力调试台没有做：调试协议用“原始请求”，其它能力可以经 MCP 调用。

分类页完全由数据驱动：功能描述符给出 ID、分类、状态、选项 Schema，页面用派生字符串键取标题与说明。新增功能不需要改页面代码。

## 7. 主题与适配

- 外观与交互照搬旧版的设计系统 NukeUI（`dev` 分支的 `core/designsystem`，Compose）。`ui/web/src/nukeui/` 是它的网页版：尺寸、颜色、时长与 Compose 代码一致（1 dp = 1 px），不依赖本项目的其它代码，页面只从 `nukeui/index.ts` 导入。没有用到的组件（底部抽屉、溢出菜单）没有移植。
- 强调色由 `color.ts` 换算成各处用到的颜色；与底色太接近的会调整明度，对比度至少 2.1，小字至少 4.5。没有选过时不保存，用默认色。
- 背景图片由系统的图片选择器选取，缩小到屏幕大小，以 `data:` URL 存在模块数据目录的 `background` 文件里（上限 8 MiB），经 `module.background.get` 交给页面。它不进配置备份，也不提供给 MCP。
- 点击效果：`press.ts` 用一个全局监听器处理所有带 `data-press` 的元素。按下时按弹簧（阻尼比 0.5，刚度 300）缩小 4 px，随手指倾斜，松手弹回；开始滚动即取消。快速轻点时也会先压下七成再弹回，这一点比原版更明显。
- 其它动画用 CSS。Compose 的弹簧曲线换算成 `linear()`，不支持它的 WebView（Chrome 113 以前）用相近的 `cubic-bezier`。系统关闭动画时全部停用。
- 主题默认跟随抖音的夜间模式（`Configuration.uiMode`），也可以固定为浅色或深色；经 `ui.init` 与 `ui.themeChanged` 告知页面，页面切换 CSS 变量。
- 全屏 Dialog 采用边到边布局，系统栏边距经 `ui.init` 与 `ui.insetsChanged` 传给页面。

## 8. 安全

- 页面只从模块 APK 的 assets 读取，用 `loadDataWithBaseURL("https://nuke.invalid/", html, "text/html", "utf-8", null)` 加载。
- `shouldOverrideUrlLoading` 拒绝一切导航；`shouldInterceptRequest` 对除 `data:` 以外的任何请求返回 403（`loadDataWithBaseURL` 的主文档本身经 `data:` 加载，也会进入这个回调）；页面内声明 CSP：`default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; img-src data:`。
- WebView 设置：`allowFileAccess = false`、`allowContentAccess = false`、禁止混合内容、关闭地理位置。
- Bridge 对象只注册在这个 WebView 上。
- 只在调试构建中开启 `WebView.setWebContentsDebuggingEnabled(true)`。
- WebView 只在主进程创建。

## 9. 模块自身 App

模块 APK 有一个最小的启动 Activity（`android.app.Activity`，不用 AndroidX），用于 LSPosed 的"模块设置"按钮与桌面图标：

- 加载同一个 `index.html`，`ui.init` 返回 `mode = standalone`。
- 页面在该模式下显示：激活状态、"在抖音中打开设置"（见第 2 节备用入口）、启用步骤、"导出 Zygisk 安装包"（端点 `app.export_apk`：用系统文件选择器把 APK 原始字节保存为 `.zip`，可直接作为 Magisk 模块安装）、外观设置、桌面图标开关、版本、开源许可和项目链接。
- 不显示功能与配置，因为它们存放在抖音的数据目录里。外观设置也是两份：这里改的只影响这个 App，存在它自己的 `config.json`。

激活状态由 `Activation` 判断，端点是 `app.status.get`，变化时发 `status.changed`：

| 状态 | 条件 |
|---|---|
| `ACTIVE` | 经典框架加载了模块（见 [04 第 2 节](04-loaders.md#2-入口元数据)），或 API 102 服务的作用域里有抖音 |
| `STALE` | 同上，但服务报告抖音的进程里运行的不是当前版本 |
| `UNSUPPORTED` | 同上，但抖音没有以 64 位 ARM 运行 |
| `OUT_OF_SCOPE` | 服务已连接，作用域里没有抖音 |
| `NONE` | 两者都没有。Zygisk 从这里看不到，页面会说明 |

桌面图标是 `activity-alias` `.MainActivityLauncher`，端点 `app.icon.set` 只启用或停用它。`MainActivity` 自己保留 `MODULE_SETTINGS`，所以隐藏后框架管理器仍能打开；没有框架时页面会先提醒，隐藏后只有重新安装才能找回图标。

## 10. 开发与调试

- 浏览器开发：`npm run dev`，使用 `src/mock/main.tsx` 模拟 Bridge，假数据也在其中，字符串来自三份 `strings.xml` 生成的 JSON（只用于开发）。查询参数 `theme=dark`、`lang=en`、`empty`、`fail`、`damaged`、`standalone` 切换场景，`open=消息|chat.auto_read` 依次点击含有这些文字的按钮。
- 设备调试：调试构建中用 `chrome://inspect` 连接抖音内的 WebView。
- 类型检查：`tsc --noEmit` 作为构建的一部分；Bridge 消息类型在 `src/bridge/protocol.ts` 中定义。
