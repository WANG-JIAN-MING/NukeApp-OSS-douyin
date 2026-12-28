# 07 功能层

## 1. 定义

功能是用户能在配置界面里开关的模块行为，例如"禁用双击点赞""跳过开屏广告""隐藏某个入口"。功能可以：

- 通过 `HookService` Hook 抖音（目标来自已声明的查询）；
- 调用已声明的能力；
- 订阅已声明的事件；
- 读取自己的选项。

功能**不能**：

- 自己实现"对抖音做一个动作"。需要的动作如果还没有对应能力，就先新增能力。
- 引用其它功能，或依赖 `:capability:impl`、`:protocol:*`、`:core:loader`、`:mcp`、`:ui`。
- 自己开线程，或在生命周期之外持有 Activity、View。

## 2. 声明

下面的例子只说明写法，其中的能力不一定都有。

```kotlin
// :feature  io.github.nuke.oss.feature.chat
@Feature(
    id = "chat.auto_read",
    category = Category.CHAT,
    stage = Stage.EARLY,              // CRITICAL | EARLY | DEFERRED
    process = [ProcessKind.MAIN],     // 默认只在主进程
    hotToggle = true,                 // 开关无需重启抖音
)
@Requires(capabilities = [MarkConversationRead::class], events = [MessageReceived::class])
object AutoRead : FeatureEntry {
    val friends = boolOption(default = true)      // 选项键取属性名：friends
    val groups = boolOption(default = false)

    override fun FeatureScope.install() {
        events.subscribe(MessageReceived) { event ->
            if (!config[optionFor(event.peer.type)]) return@subscribe
            // 实际代码对同一会话同时只发一次调用，期间到达的消息共用下一次
            caps.newCall(MarkConversationRead, MarkConversationRead.Request(event.peer)).enqueue { }
        }
    }
}
```

- `id`：`<领域>.<名称>`，发布后不改名。标题与说明的字符串键由 ID 派生（`feature_chat_auto_read_title` / `_desc`），见 [03](03-i18n.md#4-键命名)。
- 功能是 `object` 或有无参构造器的类；KSP 拒绝 abstract、inner、泛型类。
- `@Requires` 与 `@Optional` 的含义见 [06](06-query.md#3-声明依赖)。
- `FeatureEntry`、`FeatureScope` 与选项 DSL 位于 `:feature:api`。`:feature` 中的用户功能和 `:ui` 中的系统功能都依赖它。

## 3. 安装阶段

| 阶段 | 时机 | 用途 |
|---|---|---|
| `CRITICAL` | `Application.onCreate` 之前，同步 | 必须在抖音初始化前生效的 Hook；尽量少用 |
| `EARLY`（默认） | `Application.onCreate` 成功返回后，同步，先于首个 Activity | 大多数功能 |
| `DEFERRED` | 首帧之后 | 与启动无关、可以晚装的功能 |

运行时先按进程、阶段、可用性（查询、依赖、失败记录、安全模式、用户开关）筛选，再实例化选中的功能，最后按阶段安装。`install` 总是在主线程上调用；耗时工作交给作用域提供的执行器。

## 4. 作用域

```kotlin
interface FeatureScope {
    val hooks: HookService          // 所有者已绑定为本功能
    val queries: QueryResults       // 只能取已声明的查询
    val caps: CapabilityClient      // 调用方已绑定为 Caller.Feature(id)，只能调已声明的能力
    val events: FeatureEvents       // 只能订阅已声明的事件
    val config: FeatureConfig       // 本功能的选项，读取时总是当前值，可监听变化
    val ui: FeatureUi               // 当前 Activity、Toast、对话框，Activity 前后台切换
    val folder: File                // 本功能在抖音私有目录里的文件夹
    val isClosed: Boolean           // 供后台的长任务检查
    fun post(delayMs: Long = 0, action: () -> Unit): Pending    // 主线程，可取消
    fun background(action: () -> Unit)                          // 可以等待文件与网络的线程
    fun isAvailable(dependency): Boolean    // 用于 @Optional 依赖
    fun onClose(action: () -> Unit)
}
```

Hook 动词（见 [04](04-loaders.md)）可直接在作用域上使用，目标是已声明的查询或 `Method`：

```kotlin
override fun FeatureScope.install() {
    forceResult(ChatQueries.PokeCooldown, true)
    skip(ChatQueries.ReactionMenu, ChatQueries.ReactionTail)
    before(ChatQueries.DrawerDrag) { if (arg<Float>(0) < 0) returnEarly(false) }
    mapResult<Int>(GroupQueries.NoticeCount) { if (it > config[limit]) 0 else it }
}
```

- 功能拥有的订阅和资源都属于它的作用域。关闭作用域时全部释放，关闭是幂等的。
- 安装失败时回滚已注册的内容，并写失败记录。
- `post`、`background` 与界面回调里抛出的异常记为 `EVENT_DELIVERY`，功能继续运行；作用域关闭后它们不再执行。
- 读写文件、等待能力结果（`execute()`）只能在 `background` 里。
- Hook 回调里抛出的异常不会传进抖音：该功能在本进程立即停用，写失败记录，下次启动时保持锁定，直到用户在诊断页清除（见 [11](11-diagnostics.md#3-失败记录)）。

### 定时工作与运行记录

自动续火花、领取火星、喂小火人这类功能没有 Hook，由 `feature/common/Work.kt` 的 `repeatedly` 在后台一轮轮执行，每轮返回要等多久。规则：

- 对账号有影响的动作，**先把"已做"写进磁盘再执行**。结果不明（`TIMEOUT`、`INTERNAL`）按已做处理，不重发；只有确定没有发出（`NOT_READY` 等）才撤销记录，稍后再试。
- 记录文件损坏时按"都已做过"处理，不能当成空文件。
- 每一步之前重新检查账号、选项与作用域。
- 做了什么写进 `RecordBook`（`folder/records.json`，最多 200 条，相同的失败只留最近一次）。有记录的功能，选项对话框里会出现"运行记录"。记录里有好友的名字，所以不进入日志、诊断报告，也不提供给 MCP；"清除模块数据"会删除它。

## 5. 开关与热切换

- `hotToggle = true`：关闭时关闭作用域（卸载订阅），开启时立即安装。
- `hotToggle = false`：配置界面显示"重启抖音后生效"。
- 无论哪种，Hook 的物理卸载能力由后端决定（见 [04](04-loaders.md#语义规则)），功能逻辑上的停用总是立即生效。

## 6. 选项

选项是功能对象上类型为 `Option<*>` 的属性。KSP 读取这些属性的名称与类型，生成设置 Schema 和派生字符串键，配置界面按 Schema 通用渲染。**新增功能通常不需要写任何 React 代码。**

| 类型 | 声明 | 界面控件 |
|---|---|---|
| 布尔 | `boolOption(default)` | 开关 |
| 整数 | `intOption(default, range)` | 数字输入或滑块 |
| 字符串 | `stringOption(default, maxLength)` | 文本框 |
| 枚举 | `enumOption(default = Mode.ALL)`，取值来自 Kotlin 枚举类型 | 单选 |
| 多选 | `enumSetOption<E>(默认值…)`，取值来自 Kotlin 枚举类型；存储里不认识的取值忽略，其余照用 | 多选对话框 |
| 字符串列表 | `stringListOption(maxItems)` | 列表编辑 |
| 会话列表 | `peerListOption(groups, maxItems)` | 好友与群聊选择 |
| 每个会话一个数字 | `peerNumbersOption(range, groups, maxItems)`，类型为 `Map<String, Int>`；键 `*` 代表其余会话，存储为 `会话ID=数字` 的列表 | 好友与群聊，每行一个数字框 |
| 好友分组 | `peerGroupsOption(maxItems, maxPeers)`，类型为 `List<PeerGroup>`；存储为 `{name, peers, picture}` 的列表，名称不能重复，`picture` 是不超过 32 KiB 的 `data:` 图片或空 | 分组列表，每组可改名称、头像和好友 |

- 选项键取属性名（转成小写下划线），所以属性名发布后不改。
- 枚举选项（单选与多选）必须使用 Kotlin 枚举类型，KSP 才能在编译期列出全部取值，生成 `option_<功能ID>_<选项键>_<取值>` 这类键并交给 `checkStrings` 检查。
- 默认值、范围等写在调用参数里，只在运行时使用；生成的描述符直接引用这些属性读取它们。

## 7. 配置存储

- 配置存放在宿主数据目录 `no_backup/nuke-oss/config.json`，结构为"全局设置 + 每个功能的开关与选项值"。卸载模块不会删除它；配置界面提供"清除模块数据"。
- 只有主进程写入。写入方式：读最新值 → 修改 → 写临时文件 → `fsync` → 原子改名 → 递增代次。
- 其它进程用 `FileObserver` 监听改名事件，按代次重新加载。
- 支持导出与导入（JSON）；导入时先完整解码与校验，再一次性提交，损坏的备份不会部分写入。导出内容不包含 MCP 令牌。

## 8. 系统功能

少数功能属于模块自身，始终开启，不能被失败记录锁定（但失败仍会记录），在安全模式下也运行：

| ID | 位置 | 作用 |
|---|---|---|
| `system.settings_entry` | `:ui` | 在抖音设置页加一行入口，打开配置界面（见 [10](10-webui.md#2-入口与容器)） |
| `system.init` | `:app` | 扫描进度、扫描结果弹窗、重启提示 |

## 9. 默认值与分类

- 用户功能默认关闭。只有声明了 `defaultEnabled = true` 的默认开启，目前是 `gestures.disable_double_tap_like`。配置里没有记录开关时用默认值；只改选项不算碰过开关。
- 分类与旧版相同，名称的字符串键是 `category_<分类>`。首页按三个分区排列，没有功能的分类不显示：

  | 分区 | 分类 |
  |---|---|
  | 视频 | `feed`、`playback`、`quality`、`video`、`gestures`、`danmaku`、`ads` |
  | 社交 | `comments`、`chat`、`chat_extras`、`sharing`、`profile`、`privacy` |
  | 应用 | `layout`、`wellbeing`、`system`、`other` |

## 10. 迁移旧功能

迁移旧版（`dev` 分支）的功能时：

1. 先把功能里"对抖音做动作"的部分拆成能力（契约 + 处理器）。
2. 把定位逻辑改写为 `:query` 中的查询对象，写清锚点注释；类名没有混淆时用 `HostMethod`。
3. 功能本身只保留 Hook 与业务判断，用 `@Requires` 声明全部依赖。
4. 文案全部移入 `:i18n`，补齐三种语言。
5. 旧版的测试说明了功能该做什么，照着写新测试。

旧版的功能已全部迁移，共 112 项，都还没有在真机上验证；清单见 [第三阶段真机测试](testing-phase3.md)。没有迁移的只有脚本功能和 NukePatcher，它们按计划移除。

新增功能时可以参考这几种典型写法：

| ID | 做法 |
|---|---|
| `ads.skip_mini_app_popups` | 最简单的一种：不执行一个方法 |
| `quality.force_high` | 改写参数和返回值 |
| `sharing.trim_panel` | 带选项，过滤抖音的列表 |
| `gestures.confirm_taps` | 每个操作各自可选的查询；先拦下调用，用户同意后原样再调用一次 |
| `sharing.friend_groups` | 后台取数据、主线程调用抖音、向界面添加内容并在关闭时移除 |
| `chat.auto_streak` | 定时工作与运行记录 |
| `ads.skip_mini_app_videos` | 运行在小程序进程里 |
