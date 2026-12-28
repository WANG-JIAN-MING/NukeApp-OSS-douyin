# 08 协议层

## 1. 定位

协议层负责抖音私信协议本身：Protobuf 的读写，以及经抖音自己的 IM SDK 收发请求。它不依赖能力层，只有 `:capability:impl` 使用它。

- 能抖音自己的界面代码做到的事（例如发消息）优先用那些代码，处理器见 [05](05-capability.md)。协议层留给没有现成入口的请求。
- 模块不改动抖音的加密、签名与登录流程，也不自己开连接：请求交给抖音的 SDK，外壳里的账号信息由它填。
- 旧版用 Rust 实现了同样的东西（`dev` 分支的 `nuke-protocol-core`），行为以它为准。

## 2. 模块划分

| 模块 | 类型 | 内容 |
|---|---|---|
| `:protocol:codec` | 纯 JVM | Protobuf 线格式读写、动态消息模型、JSON ↔ Protobuf 映射、输入上限 |
| `:protocol:transport` | Android | 经 IM SDK 发送请求、核对回包 |

`:protocol:codec` 与 FuckQQ 的同名模块基本相同，少了 OIDB。

## 3. 编解码

- `ProtoWriter` / `ProtoReader`：varint、zigzag、fixed32、fixed64、length-delimited 和少见的 group。全部手写，零依赖。
- 没有 `.proto` 时用动态模型 `ProtoMessage`（字段号 → 值列表），两种解码模式：

| 模式 | 行为 | 用途 |
|---|---|---|
| `STRICT` | 只按线格式解码：wire type 2 一律是字节串 | 分析协议，编辑后重新编码 |
| `LENIENT` | 尝试把字节串解释为字符串或嵌套消息 | 展示与快速读取 |

编辑后重新编码必须基于 `STRICT`。未知字段与字段顺序由 `ProtoMessage` 原样保留。

JSON 映射：

- 键是字段号字符串；重复字段用数组。
- 普通字符串按 UTF-8；二进制用 `{"$hex": "..."}` 或 `{"$base64": "..."}`。
- 定宽类型与 group 用显式包装：`{"$fixed32": 1}`、`{"$fixed64": "..."}`、`{"$group": {...}}`。绝对值超过 2^53 的 varint 输出为 `{"$varint": "..."}`。
- 不同字段之间的顺序与过长的 varint 不保留；需要逐字节还原时用 `ProtoMessage`。
- `LENIENT` 下可打印的 UTF-8 优先当作文本，其次才当作消息；最多猜测 16384 个字段，超出的部分保持十六进制。
- group 在 JSON 中每层占两级，嵌套超过 15 层的 group 解码后无法再交给 `proto_encode`（`StrictJson` 限 32 层）。

解码默认最多 1 MiB、32 层、16384 个节点，超限直接失败，不截断成"成功"。

## 4. 传输

```kotlin
class ImRequest(val cmd: Int, val inboxType: Int, val body: ByteArray)   // body 是 RequestBody

sealed interface ImResult {
    class Ok(val status: Int?, val body: ByteArray) : ImResult           // body 是整个 Response
    class Failed(val reason: ImFailure, val message: String, val hostCode: Int? = null) : ImResult
}

fun interface ImClient {
    fun send(request: ImRequest, callback: (ImResult) -> Unit)
}
```

- `DouyinImClient` 用 `HostSubclass`（见 [12](12-host-access.md#3-实现抖音的接口与抽象类)）继承 SDK 的请求处理器，把 `RequestBody` 交给 SDK。SDK 填好外壳、选择长连接或 HTTP、重连，都与抖音自己的请求相同。
- 回包须与请求的命令相符，否则是 `MALFORMED`。
- 回包里服务器的状态（`status`）与业务结果分开：`ImResult.Ok` 只说明收到了回包。
- 从不自动重试。没有回包不代表服务器没有处理，超时由能力运行时报告为 `TIMEOUT`。

网页接口（火花、宠物）不属于这一层：它们经抖音给内嵌网页用的网络发出，见 `capability/impl` 的 `PageNetwork`。

## 5. 协议能力

| ID | 风险 | 请求 | 响应 |
|---|---|---|---|
| `protocol.proto_decode` | READ | `{bytes, mode?: STRICT|LENIENT}` | `{message: 动态消息 JSON}` |
| `protocol.proto_encode` | READ | `{message: 动态消息 JSON}` | `{bytes}` |
| `protocol.im_send` | DESTRUCTIVE | `{cmd, body, bodyTag?, inboxType?}` | `{status, error, body}` |

`bytes` 与 `body` 是 base64 字符串。`im_send` 的 `body` 是完整的 `RequestBody`；给了 `bodyTag` 时只是其中属于该命令的一段，由模块包上字段号。

`DESTRUCTIVE` 意味着：MCP 令牌必须有 `destructive` 作用域，并且用户在配置界面中单独启用了该能力；配置界面调用时先弹确认。

## 6. 安全

- 限流：每个调用方每分钟 10 个，全部合计 30 个。请求最多 4 MiB，回包最多 700 KiB。
- 没有命令黑名单。IM SDK 的命令号都属于消息服务，登录与鉴权走抖音的另一套接口，这里到不了。如果以后发现某个命令会交出密钥，就在 `ImSendHandler` 里拒绝它。
- 限定了可达会话的 MCP 令牌不能调用没有会话参数的 `DESTRUCTIVE` 能力，因为原始请求可以发往任何会话。
- 日志与诊断报告不包含请求和回包的内容。

## 7. 测试

- `:protocol:codec`：已知字节与已知结构互转、`STRICT` 往返无损、上限与畸形输入。
- `:protocol:transport`：用同名的替身类在 JVM 上测试继承、回包核对与失败路径。真实的 SDK 只能在设备上测。
