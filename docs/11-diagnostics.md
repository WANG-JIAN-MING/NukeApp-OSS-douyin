# 11 诊断

失败记录即锁定，在诊断页清除后解锁；另有安全模式。功能、能力、事件和查询用同一套机制。

## 1. 目标

- 任何不可用都能回答"为什么"：原因链可在界面展示、可导出。
- 一个功能或能力出错，只影响它自己和依赖它的部分，抖音照常运行。
- 反复出错不刷屏、不拖慢宿主：同一主体在一个进程里只记录第一次。
- 诊断数据只留在本机，不包含聊天内容和密钥。

## 2. 可用性状态

功能、能力、事件共用一套状态，由依赖图求解得出：

| 状态 | 含义 | 如何解除 |
|---|---|---|
| `AVAILABLE` | 可用 | — |
| `PENDING` | 依赖的查询尚未扫描（首次启动或缓存缺失） | 扫描完成；部分项目需要重启抖音 |
| `LOCKED_QUERY` | 依赖的查询失败：`NOT_FOUND`、`AMBIGUOUS`、`ERROR`、`RESOLVE_FAILED`、`DEPENDENCY_FAILED` | 抖音或模块更新后自动重扫；或手动"重新扫描" |
| `LOCKED_DEPENDENCY` | 依赖的能力或事件被锁定 | 随上游解除 |
| `LOCKED_FAILURE` | 存在未清除的失败记录 | 在诊断页清除记录 |
| `UNSUPPORTED_LOADER` | 需要的 Hook 能力当前加载方式不支持（例如 XP82 下的 `intercept`） | 换用其它加载方式 |
| `DISABLED` | 用户关闭（仅功能） | 用户开启 |
| `SAFE_MODE` | 安全模式下不安装 | 退出安全模式 |
| `NOT_IN_PROCESS` | 不在当前进程运行 | — |

原因链是一个列表，从被锁定的主体一直指向根因：

```kotlin
data class LockReason(val kind: LockKind, val subjectId: String, val detail: String?)
// 例如：[CAPABILITY conversation.mark_read] → [QUERY message.MarkRead NOT_FOUND]
```

界面用 `lock_<kind>` 字符串本地化展示；`detail` 是英文技术信息，放在可展开区域。

## 3. 失败记录

```kotlin
data class FailureRecord(
    val ownerType: OwnerType,     // FEATURE | CAPABILITY | EVENT | QUERY | SYSTEM
    val ownerId: String,
    val phase: FailurePhase,
    val errorClass: String,
    val message: String?,         // 截断到 2000 字符
    val stackTrace: String,       // 截断到 16000 字符
    val timestamp: Long,
    val hostVersion: String,
    val hostIdentity: String,
    val loader: LoaderKind,
    val moduleBuild: String,
    val process: String,
)
```

| 阶段 | 产生时机 | 后果 |
|---|---|---|
| `QUERY` | 扫描失败 | 依赖方 `LOCKED_QUERY`（由缓存表示，不是失败记录本身锁定） |
| `QUERY_RESOLVE` | 描述符在 ClassLoader 中解析失败 | 同上 |
| `BOOTSTRAP` | 处理器或事件源的预装 Hook 失败 | 该能力/事件锁定 |
| `INSTALL` | 功能安装失败（已回滚） | 该功能锁定 |
| `UNINSTALL` | 功能卸载出错 | 记录，不锁定 |
| `BEFORE_CALLBACK`、`AFTER_CALLBACK`、`REPLACE_CALLBACK` | Hook 回调抛出异常 | 功能在本进程立即停用，并锁定 |
| `HANDLER_LINKAGE` | 处理器出现链接类错误 | 能力在本进程立即锁定 |
| `HANDLER_INTERNAL` | 处理器意外异常 | 10 分钟内达到 3 次则在本进程锁定 |
| `EVENT_DELIVERY` | 订阅者回调出错 | 只影响该订阅 |

规则：

- 失败的线程（可能是 Hook 回调线程）只把记录交给单个守护线程 `fq-diagnostics` 写盘，自己不碰存储。
- 同一主体在一个进程里只保留第一次失败，之后只计数。
- 记录存于 `no_backup/nuke-oss/diagnostics/failures.json`，每个主体保留最近一条，总数上限 200。
- 系统功能（设置入口、初始化）不会被锁定，失败照常记录，保证诊断页永远打得开。
- 能力与事件的记录只在产生它的宿主代码身份下锁定，抖音更新后重新尝试。
- 清除记录：能力与事件立即解锁；功能在下次启动时解锁（支持热切换的功能立即重新安装）。

## 4. 安全模式

- 安全模式下只运行系统功能、配置界面与诊断；不安装任何用户功能、能力处理器的预装 Hook 与事件源，MCP 不启动。
- 手动开关位于诊断页，切换后需要重启抖音。
- **自动进入**：入口在启动早期写入启动标记 `no_backup/nuke-oss/boot.json`（连续未完成次数与时间），首帧后 15 秒仍在运行则清除；启动时的查询扫描还没结束就等它结束，这样扫描中的原生崩溃也计入。安全模式下不自动扫描，只能手动重新扫描。下次启动时如果标记还在，说明上次启动期间崩溃，计数加一；连续 3 次即自动进入安全模式，并写一条 `SYSTEM` 失败记录 `startup_crash_loop`。

## 5. Zygisk 启动记录

Zygisk 模式下，模块可能在 Java 代码运行之前就失败，所以原生层与 Java 引导会把关键阶段写入宿主的 `cache/nuke-zygisk.txt`（子进程在文件名后加上进程的后缀，例如 `nuke-zygisk-push.txt`）：

```text
pre_ok | pre_fail:<原因>
artifacts_written
classloader_ok
natives_registered
bootstrap_returned | bootstrap_failed:<原因> | skipped:crashed starts
```

- **启动保护**：准备 ART 时的原生崩溃发生在安全模式能计数之前。因此原生层在调用 `bootstrap` 前于 `code_cache/nuke-<摘要>/starts-<进程名>` 计数，宿主的 Application 创建后由 Kotlin 删除；连续 3 次没有走到那一步就不再启动模块，记录 `skipped:crashed starts`，抖音照常运行。安装另一个构建，或在系统设置中清除抖音的缓存后会重新尝试。
- 关于页与诊断报告包含主进程的这份记录，所以原因里只写模块自己的文字、文件名与错误号，异常只写类名。
- 完全没有这个文件：Zygisk 没有加载模块，或抖音在排除列表中。
- 配置界面打不开时，用户可以用 Root 读取该文件，或查看 logcat 标签 `NukeApp-OSS/Zygisk`。

## 6. 诊断报告

诊断页"导出报告"生成一份 JSON，可复制或分享：

| 部分 | 内容 |
|---|---|
| 构建 | 模块版本、构建 ID、构建类型 |
| 加载 | 加载方式、框架名与 API 版本、Zygisk 启动记录 |
| 设备 | Android 版本、SDK、ABI；品牌、型号、芯片、安全补丁、系统版本号、内核。都只能区分机型，不能区分具体哪一台 |
| 宿主 | 抖音版本、宿主代码身份摘要 |
| 查询 | 总数、成功、失败、待扫描；失败项的 ID 与状态 |
| 可用性 | 所有非 `AVAILABLE` 主体及原因链 |
| 失败记录 | 全部记录（已截断） |
| 能力审计 | 按能力与结果码的调用计数；最近若干条调用的 ID、结果码、耗时 |
| MCP | 是否开启、监听地址与端口、令牌数量 |
| 配置 | 已开启的功能 ID 列表 |

报告**不包含**：消息内容、协议包内容、MCP 令牌、功能选项的取值（可能含会话 ID）、完整的用户 ID（只保留首尾两位）。

## 7. 日志

- 统一经 `:core:runtime` 的 `Log` 接口，标签为 `NukeApp-OSS/<子系统>`。
- 发布构建经 R8 `-assumenosideeffects` 去掉 verbose 与 debug 级别日志。
- 日志使用英文；不打印消息内容、协议包体、令牌与完整的用户 ID。

## 8. 设备检测

点主页的头像，或从诊断页进入。它由用户打开页面时运行一次，只读地看这台设备和抖音主进程，结果只显示在页面上：不保存，不进诊断报告，不发送，也不影响任何功能。端点 `module.device.check` 只给页面，不给 MCP。

`native/risk`（Rust，`no_std`）编成 `libnuke_risk.so`，打开页面时才加载。它按固定顺序跑 17 项检测，每项给出级别与一句英文说明：

| 检测 | 看什么 |
|---|---|
| `debugger` | `/proc/self/status` 的 `TracerPid` |
| `injection` | 环境变量 `LD_PRELOAD`、`LD_AUDIT` |
| `frida` | 内存映射、线程名、打开的文件里的 Frida 痕迹 |
| `descriptors` | 调试服务器或内存转储的文件描述符 |
| `signature_path` | 签名校验库（`libnuke_guard.so`）与 libc 的可执行代码是否和文件一致 |
| `maps_tools` | 内存映射里有名字的工具：Xposed 系、Riru/Zygisk、Magisk、KernelSU/APatch、其它 Hook 库、ARM 转译层 |
| `maps_memory` | 可写又可执行的映射、来自 memfd 或已删除文件的代码（JIT 的不算）、位置异常的签名校验库 |
| `network` | Frida 默认端口与 socket、环境变量里的代理 |
| `root` | 常见位置的 `su` |
| `bootloader` | 解锁状态、验证启动、dm-verity |
| `selinux`、`selinux_policy` | 是否强制；策略计数器是否和正常启动一致 |
| `kernel_exposure` | 内核符号地址、`/proc/kcore` 是否可读 |
| `mounts` | Root 工具的挂载、系统分区是 overlay 或可写 |
| `build` | 可调试构建、`ro.secure`、test-keys |
| `emulator` | 模拟器、转译层，以及四项结构探针是否全部失败 |
| `adbd` | 调试桥是否在运行 |

- **级别**：`ok`；`info`，常见于本模块的用户（Root、解锁），只提示；`warn`，系统的某项保护被削弱；`alert`，进程里有调试器、注入或插桩工具，或代码被改过；`unknown`，读不到，不等于没问题。
- **标志位与绊线**：每项检测会置位相关的标志，共 29 个，分硬证据、弱证据、设备状态、备注四类。硬证据自己就触发绊线，弱证据与 `KERNEL_TAMPER` 只在有硬证据时一起计入。所以只是 Root 过的手机不会触发。
- **结论**：有 `alert` 或绊线触发为"发现了调试器、注入或插桩工具"；否则有 `warn` 为"某项保护被削弱"；全部读不到为"没能检测"；其余为"没有发现问题"。
- **局限**：能 Hook libc 或系统的工具可以让读数失真；Root 管理器会对应用隐藏 `su`；`selinux_policy` 与结构探针是经验值。调试版与 Zygisk 方式没有加载 `libnuke_guard.so`，`signature_path` 显示未知。应用自己也可能改写 libc 的代码（用于监控或修复），那样没有注入也会报 `alert`；抖音是否这样做还没有在真机上确认。
