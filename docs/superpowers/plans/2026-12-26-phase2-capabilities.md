# Phase 2: capabilities, events and the protocol layer

> Executed inline with superpowers:executing-plans; ledger in `.superpowers/sdd/2026-12-26-phase2-capabilities/progress.md`.

**Goal:** everything the old MCP server and the old sender could do becomes a capability with a contract, on top of queries.

**Architecture:** `:protocol:codec` (pure JVM) and `:protocol:transport` (Douyin's own IM client) below `:capability:impl`; host objects are reached with `HostClass/HostMethod/HostField`, DexKit queries and `Members`. Host classes that must be subclassed are generated with an own small DEX writer in `:core:host`.

**Spec:** `docs/05-capability.md`, `docs/06-query.md`, `docs/08-protocol.md`, `docs/09-mcp.md`, `docs/12-host-access.md`; behaviour comes from the `dev` branch.

## Global constraints

- Runtime dependencies stay Kotlin's standard library and DexKit; dexmaker does not come back.
- Nothing that sends is ever retried; an outcome that is not known is reported as not known.
- Message texts, packet bodies and tokens are never logged.
- Every capability has a title and a description in three languages; commits carry no attribution.

## Review focus

- An answer of Douyin that comes twice, late, or on another thread.
- A switch of accounts between building and sending.
- A path that leads out of shared storage, or to an app's own folder, through a link.
- Lists that Douyin changes while they are read; members that are null.
- A MCP token limited to conversations that calls something which names none.

## Tasks

- [ ] **1. Codec.** Copy fuckqq's `:protocol:codec` without OIDB, with its tests. Register the module in settings, `BoundaryRules`, docs/02.
- [ ] **2. DEX subclass.** `HostSubclass.create(parent, constructor, overrides, handler)` in `:core:host`: one class whose overridden methods call an `InvocationHandler`. Tests parse the bytes; `dexdump` accepts them.
- [ ] **3. Transport.** `ImClient.send(cmd, inboxType, body, timeoutMs, callback): Cancellable` over the IM request handler, answers correlated by command and sequence; `CommandGuard`.
- [ ] **4. Contacts.** `contact.list_friends`, `group.list` (READ; `name`, `offset`, `limit`, `total`).
- [ ] **5. Sending.** `message.send` (WRITE) with `Element.Text` and `Element.Image`; one at a time, 10 s for the receipt, 45 s for an upload.
- [ ] **6. Conversations.** `conversation.mark_all_read` (WRITE).
- [ ] **7. Rewards.** `reward.claim_sparks`, `reward.claim_closeness` (WRITE; `skip`/`next`; 40 s a run).
- [ ] **8. Protocol.** `protocol.im_send` (DESTRUCTIVE), `protocol.proto_decode`, `protocol.proto_encode` (READ); 10 raw packets a minute for a caller, 30 for all.
- [ ] **9. Events.** `message.received` (READ, message content).
- [ ] **10. Limits.** MCP body and `StrictJson` take 8 MiB, so that a picture of 5 MB fits.
- [ ] **11. Docs, review by a fresh subagent, release checks, size budget.**
