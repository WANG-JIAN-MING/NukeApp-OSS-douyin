# 08 协议层

**尚未实现**，属于第二阶段。这里只记录已经定下的边界。

- 分两个模块：`:protocol:codec`（纯 JVM，字节与结构互转，不带 Protobuf 运行时）和 `:protocol:transport`（借抖音自己的通道收发）。两者都不知道能力层的存在。
- 旧版用 Rust 实现了抖音私信的收发（`dev` 分支的 `nuke-protocol-core`）。行为以它为准，用 Kotlin 重写。
- 只有 `:capability:impl` 使用协议层。发原始包的能力属于 `DESTRUCTIVE`，登录与鉴权类命令一律拒绝。
- 包的内容不写入日志和诊断报告。
