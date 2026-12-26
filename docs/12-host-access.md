# 12 宿主访问

## 1. 访问抖音的三种方式

| 方式 | 适用对象 | 出问题时 |
|---|---|---|
| **Stub**：compileOnly 桩 + HybridClassLoader，像普通代码一样直接调用 | 按名稳定的类：清单中声明的组件，以及没有混淆的类 | 用 `HostMethod` 预检，失败则锁定依赖方；漏检的 `LinkageError` 由调度器捕获并锁定 |
| **查询**：`HostMethod` 按签名反射，或由 DexKit 定位后反射 | 需要 Hook 的方法；被混淆的类、方法、字段 | 扫描失败则锁定依赖方（见 [06](06-query.md)） |
| **按名反射**（`Members`） | 类名被混淆而成员名稳定的对象 | 由调用方处理异常 |

优先级：能用 Stub 的用 Stub（可读、有类型检查），混淆的用查询，按名反射只作补充。

## 2. Stub 模块

- `:stub:douyin` 是 Java library，源码按宿主包名组织，方法体统一 `throw new RuntimeException("Stub!")`。
- 所有模块只以 `compileOnly` 使用它，永远不打包。`checkApkContents` 扫描 dex，出现 `com/ss/`、`com/bytedance/` 等宿主包下的类即失败；实现了宿主接口却缺少其方法的类也会失败，因为 R8 看不到 Stub 时会把只由抖音调用的回调方法删掉。
- R8 对这些宿主类型只看得到未解析的引用，用 `-dontwarn` 处理。
- 只放实际用到的类和成员。
- 修改 Stub 签名时，同步修改对应的 `HostMethod`。

## 3. HybridClassLoader

模块代码由框架（或 Zygisk 的 `InMemoryDexClassLoader`）加载，它的父加载器看不到抖音的类，直接引用 Stub 会抛 `NoClassDefFoundError`。做法是把模块 ClassLoader 的父加载器换成 `HybridClassLoader`。

```text
模块 ClassLoader（先委托父加载器）
 └─ 父：HybridClassLoader
      ├─ 类名以宿主前缀开头（com.ss.、com.bytedance.）→ 宿主 ClassLoader
      └─ 其它 → 原父加载器（BootClassLoader）
```

- 只有宿主前缀交给宿主。抖音自带 Kotlin 标准库，`kotlin.*` 等必须继续由模块自己加载，否则会拿到抖音的版本。
- 安装时机：入口仲裁成功之后、任何引用 Stub 的类被加载之前。三种加载方式走同一段代码。
- 宿主打了热修复时，`attach` 之后运行的可能是另一个加载器（`app.classLoader`）。此时在引用任何抖音类之前把 `HybridClassLoader` 指向它；否则模块看到的是补丁前的另一份类，静态字段全是空的。
- 通过反射替换 `ClassLoader.parent`，需要隐藏 API 豁免（第 7 节）。
- 宿主前缀表只有一个权威来源：`core/host/host-prefixes.txt`（每行一个前缀）。`checkBoundaries` 与 `checkApkContents` 读取它，HybridClassLoader 的前缀常量也从它生成。

## 4. 核对 Stub

Stub 依赖的方法用 `HostMethod`（见 [06](06-query.md#hostmethod)）核对：在初始化时用反射确认类与方法签名在当前宿主中确实存在。

```kotlin
@QueryGroup("ads")
object AdQueries {
    object SplashCreated : HostMethod(
        "com.bytedance.ies.ugc.aweme.commercialize.splash.show.SplashAdActivity",
        "void onCreate(android.os.Bundle)",
    )
}
```

- 返回类型也要核对，因为方法调用按名称、参数与返回类型一起链接；从父类或接口继承的方法同样算存在。
- 用法与其它查询相同：用 `@Requires(queries = [AdQueries.SplashCreated::class])` 声明。
- 结果同样进入缓存与诊断；失败时依赖方状态为 `LOCKED_STUB`。
- 关键路径必须有 `HostMethod`；次要路径可以只依赖调度器对 `LinkageError` 的兜底。

## 5. 宿主服务

`:core:host` 的 `HostServices` 集中提供对抖音运行时对象的访问。只有能力处理器与事件源拿得到它，功能要对抖音做动作就调用能力。目前只有 `account()`：当前账号的用户 ID、昵称与头像网址，未登录时为 null，在主线程上取。其余随第一个使用者加入。

规则：

- 账号是边界。账号切换时，所有与账号相关的缓存失效；处理器每次调用都重新取服务对象，不跨账号持有。
- 获取路径优先使用稳定入口（Stub），必要时用查询；路径本身同样声明依赖、可被锁定。

## 6. 模块资源

模块的字符串与 WebUI 页面都在模块 APK 里。在抖音进程中使用它们时：

1. 加载器提供模块 APK 的可读路径（见 [04](04-loaders.md#1-三种入口一览)）：XP82 为 `modulePath`；API 102 为 `moduleApplicationInfo.sourceDir`；Zygisk 为原生层写入 `code_cache` 的副本。
2. 用该路径构建一个**独立的** `Resources`：首选 `PackageManager.getResourcesForApplication(ApplicationInfo)`，其中 `sourceDir` 与 `publicSourceDir` 指向该 APK；不可用时退回到新建 `AssetManager` 并 `addAssetPath`。不注入抖音自己的 `Resources`，所以模块资源 ID 与抖音互不干扰，抖音的 `AssetManager` 也不被改动。
3. 语言覆盖时，用新的 `Configuration` 重建这个 `Resources`。
4. 构建身份检查：构建时把构建 ID 同时写进 dex 中的常量与 APK 的 `assets/build-id`。读取到的 `assets/build-id` 必须与已加载 dex 中的常量一致，否则资源 ID 可能错位。不一致时拒绝使用模块资源，配置界面不可用，并写失败记录。
5. WebUI 页面经同一个 `Resources` 的 `AssetManager` 读取 `assets/webui/index.html`。

资源包 ID 设为 `0x79`（aapt2 `--allow-reserved-package-id --package-id 0x79`）。正常路径不注入宿主，用不到它；保留它是为了在必须向宿主 `Resources` 注入时（例如以后需要在抖音原生 View 中直接引用模块资源）不与抖音的 `0x7f` 冲突。

## 7. 隐藏 API

- 需要豁免的场景很少：替换 `ClassLoader.parent`、模块资源的 `addAssetPath` 退路、少量 ART 相关反射。
- 统一在 `:core:host` 的 `hiddenapi` 包里自行实现豁免，只在引导阶段调用一次，不引入 HiddenApiBypass 依赖。
- 豁免失败时如实报告，依赖它的步骤失败并记录诊断。

## 8. 边界规则

- 反射缓存以 ClassLoader 为键的一部分（弱引用），不能只用类名做键。
- `Class`、`Method`、`Field` 与宿主对象不落盘、不跨进程、不跨账号。
- 只有声明了 `compileOnly(:stub:douyin)` 的模块可以 import 宿主包（`checkBoundaries` 检查）。
- 宿主对象不进入能力的请求或响应模型。
