# 第二阶段真机测试

先完成 [第一阶段](testing-phase1.md) 的 A、B 两节。这一阶段的能力都经 MCP 调用，还没有在真实抖音里运行过。

准备：在配置界面的「MCP」页开启服务，建一个有 `read` 和 `write` 作用域的令牌，电脑上执行 `adb forward tcp:<端口> tcp:<端口>`，然后让 AI 工具连上 `http://127.0.0.1:<端口>/mcp`。没有 AI 工具时用 curl：

```bash
curl -s http://127.0.0.1:<端口>/mcp -H "Authorization: Bearer <密钥>" -H "Content-Type: application/json" \
  -H "Accept: application/json, text/event-stream" -H "MCP-Protocol-Version: 2025-11-25" \
  -d '{"jsonrpc":"2.0","id":1,"method":"tools/call","params":{"name":"contact_list_friends","arguments":{"limit":3}}}'
```

先看「能力」页：每一项都应该可用。锁定的点开看原因，并导出诊断报告。

## A. 只读

| 工具 | 应该看到 |
|---|---|
| `account_get` | 自己的用户 ID、昵称、`secUid` |
| `contact_list_friends` | 好友的备注名、头像网址、连续聊天天数，数量与抖音里一致 |
| `group_list` | 已加入的群；退出过的群不在里面 |
| `pet_get`（`peer` 用好友列表里的） | 宠物的食物与到期时间。返回 `NOT_READY` 并提到网页网络时，先在抖音里打开一次宠物页面 |
| `protocol_proto_decode`，`{"bytes":"CAU="}` | `{"message":{"1":5}}` |

## B. 会改变账号的

用小号或愿意配合的好友测。

1. `message_send` 发文字给好友，再发到群里：对方能收到，返回里有 `msgId`。
2. `message_send` 发图片，`{"type":"image","path":"/sdcard/Pictures/x.jpg"}`，勾选与不勾选 `original` 各一次。
3. 断网后发一条：返回错误，不是成功；恢复网络后不会自己补发第二条。
4. `conversation_mark_all_read`：未读数清零。
5. `reward_claim_sparks`、`reward_claim_closeness`：返回的 `claimed` 与抖音里新增的一致；马上再调一次，`claimed` 为 0。
6. `pet_feed`，`cycle` 用 `pet_get` 返回的：宠物有了新食物；用同一个 `cycle` 再调一次会被拒绝，不会喂第二次。

## C. 事件

给令牌打开「消息内容」，用 `events_poll` 轮询：

1. 好友发来文字、图片、表情各一条，都只出现一次；文字的内容正确，其余是 `other`。
2. 自己发的消息、往上翻聊天记录加载出来的旧消息不出现。

## D. 原始请求（可选）

`protocol_im_send` 需要 `destructive` 作用域，并在 MCP 页单独允许。没有想发的请求就跳过。
