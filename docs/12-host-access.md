# 12 宿主访问

## 1. 两种方式

模块不带抖音的 Stub：抖音的大部分类名和方法名都被混淆，每次更新都会变，能写进 Stub 的只占少数，还要为它们改动 ClassLoader。抖音的类、方法和字段都在运行时取得，不能写在 `import` 里。

| 方式 | 适用对象 | 出问题时 |
|---|---|---|
| **查询** | 所有要 Hook 的方法；事先知道类名或特征的类、方法、字段 | 查找失败则锁定依赖方（见 [06](06-query.md)） |
| **按名读取**（`Members`） | 类要到运行时才知道的对象，而它的成员名没有混淆 | 抛出异常，由调用方或 Hook 调度器记录 |

能用查询的都用查询：它在使用前就确认目标存在，失败时有诊断。类名已知用 `HostClass`、`HostMethod`、`HostField`，类名未知用 DexKit：

```kotlin
@QueryGroup("ads")
object AdQueries {
    private const val SPLASH = "com.bytedance.ies.ugc.aweme.commercialize.splash.show.SplashAdActivity"

    object SplashPage : HostClass(SPLASH)
    object SplashCreated : HostMethod(SPLASH, "void onCreate(android.os.Bundle)")
}
```

用 `@Requires(queries = [AdQueries.SplashPage::class])` 声明后，经 `queries.clazz(...)`、`queries.method(...)`、`queries.field(...)` 取得。

## 2. 按名读取

`Members` 在对象的实际类里按名字找方法或字段，结果按类缓存：`call(对象, 名字, 参数...)`、`callOrNull`、`fieldOrNull`、`set`。只在下面的情况用它：对象由抖音交给模块，它的类名被混淆，成员名没有。例如 `AccountProxyService.userService()` 返回的账号服务。

## 3. 实现抖音的接口与抽象类

- 接口用 `HostProxy.create(类型) { method, arguments -> ... }`，接口的类来自查询。`hashCode`、`equals` 和 `toString` 它自己回答；返回 `null` 时按返回类型换成 0、`false` 或抖音那一份 `Unit`。
- 抽象类用 `HostSubclass(父类, 构造器参数, 要覆盖的方法).newInstance(handler, 参数...)`。它在运行时写出一个很小的 DEX（`SubclassDex`），用 `InMemoryDexClassLoader` 以抖音的加载器为父加载。被覆盖的方法只能有对象参数，返回 `void`、`boolean` 或对象。旧版为此带着 dexmaker 库，现在不需要了。

## 4. ClassLoader

- 模块代码由框架（或 Zygisk 的 `InMemoryDexClassLoader`）加载，看不到抖音的类；查询一律用宿主的 ClassLoader 解析。
- 宿主打了热修复时，`attach` 之后运行的可能是另一个加载器，所以查询与宿主服务都用 `app.classLoader`，不用框架在加载时给的那个。
- 抖音自带 Kotlin 标准库，与模块的不是同一份：不能把模块的 Kotlin 函数对象直接交给抖音，要用 `Proxy` 实现抖音那一份 `kotlin.jvm.functions.FunctionN`。
- `core/host/host-prefixes.txt` 列出宿主的包名前缀。`checkBoundaries` 用它拒绝 import，`checkApkContents` 用它确认 APK 里没有抖音的类。

## 5. 宿主服务

`:core:host` 的 `HostServices` 集中提供对抖音运行时对象的访问。只有能力处理器与事件源拿得到它，功能要对抖音做动作就调用能力。

| 成员 | 内容 | 线程 |
|---|---|---|
| `account()` | 当前账号的用户 ID、昵称、`secUid` 与头像网址，未登录时为 null | 主线程 |
| `im()` | IM SDK 当前登录的用户 ID 与客户端，未就绪时为 null | 任意 |
| `folder(name)` | 模块在抖音私有目录里的一个文件夹 | 任意 |

规则：

- 账号是边界。账号切换时，所有与账号相关的缓存失效；处理器每次调用都重新取服务对象，不跨账号持有。
- 获取路径优先使用没有混淆的稳定入口。

## 6. 模块资源

模块的字符串与 WebUI 页面都在模块 APK 里。在抖音进程中使用它们时：

1. 加载器提供模块 APK 的可读路径（见 [04](04-loaders.md#1-三种入口一览)）：XP82 为 `modulePath`；API 102 为 `moduleApplicationInfo.sourceDir`；Zygisk 为原生层写入 `code_cache` 的副本。
2. 用该路径构建一个**独立的** `Resources`：首选 `PackageManager.getResourcesForApplication(ApplicationInfo)`，其中 `sourceDir` 与 `publicSourceDir` 指向该 APK；不可用时退回到新建 `AssetManager` 并 `addAssetPath`。不注入抖音自己的 `Resources`，所以模块资源 ID 与抖音互不干扰，抖音的 `AssetManager` 也不被改动。
3. 语言覆盖时，用新的 `Configuration` 重建这个 `Resources`。
4. 构建身份检查：构建时把构建 ID 同时写进 dex 中的常量与 APK 的 `assets/build-id`。读取到的 `assets/build-id` 必须与已加载 dex 中的常量一致，否则资源 ID 可能错位。不一致时拒绝使用模块资源，配置界面不可用，并写失败记录。
5. WebUI 页面经同一个 `Resources` 的 `AssetManager` 读取 `assets/webui/index.html`。

资源包 ID 设为 `0x79`（aapt2 `--allow-reserved-package-id --package-id 0x79`）。正常路径不注入宿主，用不到它；保留它是为了在必须向宿主 `Resources` 注入时（例如以后需要在抖音原生 View 中直接引用模块资源）不与抖音的 `0x7f` 冲突。

## 7. 隐藏 API

- 需要豁免的场景很少：模块资源的 `addAssetPath` 退路、少量 ART 相关反射。
- 统一在 `:core:host` 的 `hiddenapi` 包里自行实现豁免，只在引导阶段调用一次，不引入 HiddenApiBypass 依赖。
- 豁免失败时如实报告，依赖它的步骤失败并记录诊断。

## 8. 边界规则

- 反射缓存以 ClassLoader 为键的一部分（弱引用），不能只用类名做键。
- `Class`、`Method`、`Field` 与宿主对象不落盘、不跨进程、不跨账号。
- 任何模块都不得 import 宿主包（`checkBoundaries` 检查）。
- 宿主对象不进入能力的请求或响应模型。
