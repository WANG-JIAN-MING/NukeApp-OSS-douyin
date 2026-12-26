# Phase 1: Foundation Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A debug APK on the fuckqq architecture that enters Douyin through all three loaders, shows the WebUI from Douyin's settings page and runs four features that each prove a different mechanism.

**Architecture:** Import fuckqq's modules at `a8b0714`, rename them, remove everything that belongs to QQ and add Douyin's side: process scope, account, settings row, categories, options and features. The old source is not kept on the branch; read it with `git show dev:<path>`.

**Tech Stack:** Kotlin 2.4.21, KSP 2.3.14, AGP 9.1.1, DexKit 2.3.0, React 19 + Vite, Rust 1.101.0, NDK 29.0.14206865, CMake 4.1.2.

**Spec:** `docs/superpowers/specs/2026-12-26-rewrite-on-fuckqq-architecture-design.md`

## Global Constraints

- Never commit to, merge into or push to `dev`; push nothing without asking the user.
- Package and application id `io.github.nuke.oss`; resource package id `0x79`; `arm64-v8a` only; minSdk 27.
- Runtime dependencies: Kotlin standard library and DexKit only. Nothing of AndroidX, Compose, KavaRef, coroutines, FastKV or QuickJS may reach the APK (`ApkContentRules.FORBIDDEN_CLASS_PREFIXES`).
- User-visible text only in `:i18n`: `values/` (Simplified Chinese), `values-b+zh+Hant/`, `values-en/`. Identifiers, comments, logs and commit messages are English.
- Commits follow Conventional Commits (`tools/check_commit_msg.py`).
- Features are off by default except `gestures.disable_double_tap_like`.

## Review Focus

- A child process such as `com.ss.android.ugc.aweme:push` starts before the main process ever ran: it must not scan, write files or crash. (Task 2)
- An isolated `sandboxed_process` of Douyin: no entry may touch it. (Task 2)
- Setting an option of a default-on feature that the user never switched must not turn it off. (Task 4)
- The settings page opens twice, or Douyin rebuilds it: one row only. (Task 3)
- System language neither Chinese nor English: the page shows English, not Chinese. (Task 4)

---

### Task 1: Import and rename the foundation

**Files:** everything tracked in fuckqq except `docs/`, `README.md`, `capability/impl/**/{contact,conversation,group,message,protocol}`, `capability/api/**/{spec/*,model/*}`, `protocol/`, `stub/qq`, `feature/src`, `query/**/defs`; delete `apps/`, `core/`, `sdk/` and the old `tools/*` except `check_commit_msg.py`.

**Interfaces:** Produces the module graph of docs/02 with `:stub:douyin` in place of `:stub:qq` and without `:protocol:*` (phase 2). `HandlerServices(hooks, queries, host, sinks)` loses `sso` and `capture`.

- [ ] Copy, delete and rename: `io.github.dartcv.fuckqq` to `io.github.nuke.oss`, plugin ids `fuckqq.*` to `nuke.*`, `libfq_*` to `libnuke_*`, `FUCKQQ_`/`FQ_` to `NUKE_`, R8 package `fq` to `nk`, data folder `nuke-oss`.
- [ ] Remove the QQ parts from `:app`, `:core:host`, `BoundaryRules`, `ApkContentRules` tests and proguard rules. Host prefixes: `com.ss.`, `com.bytedance.`.
- [ ] `git grep -iE 'fuckqq|tencent|mobileqq|\bqq\b'` outside `docs/superpowers` finds nothing but credits.
- [ ] `./gradlew check :app:assembleDebug` passes.
- [ ] Commit `refactor!: start over on the fuckqq foundation`.

### Task 2: Douyin's processes

**Files:** `app/host-scope.properties`, `core/runtime/**/loader/HostScope.kt`, `core/runtime/**/annotation/Feature.kt`, `build-logic/**/EntryMetadata.kt`, `native/zygisk/src/scope.rs`, `tools/build_native.py`, `app/**/ApplicationLoaderProfile.kt`; tests beside each.

**Interfaces:** `HostScope(packageName: String, excludedPrefixes: Set<String>)` with `accepts(packageName, processName): Boolean` and `kindOf(processName): ProcessKind?`; `enum class ProcessKind { MAIN, MINI_APP, OTHER }`; `host-scope.properties` has `package` and `excluded`.

- [ ] Tests: the main process is `MAIN`; `:miniapp0`, `:miniappX`, `:minigame12` are `MINI_APP`; `:push` and `:miniapp` are `OTHER`; `:`, `:sandboxed_process0`, `com.ss.android.ugc.aweme2` and other packages are null. The Rust test holds the same table for `accepts`.
- [ ] Implement in Kotlin and Rust; both read the same generated values.
- [ ] Commit `feat(loader): enter Douyin's main and child processes`.

### Task 3: Settings row, account and the first capability

**Files:** `query/**/defs/{SettingQueries,AccountQueries}.kt`, `ui/**/{SettingsEntry,SettingsRow}.kt`, `core/host/**/reflect/Members.kt`, `core/host/**/service/HostServices.kt`, `capability/api/**/spec/account/GetAccount.kt`, `capability/impl/**/account/GetAccountHandler.kt`, `app/**/AccountCard.kt`.

**Interfaces:**
- `HostServices { fun account(): Account? }`, `data class Account(val uid: String, val nickname: String?, val avatarUrls: List<String>)`.
- Capability `account.get` (READ): `Response(uid: String, nickname: String?)`.
- `Members`: `callNoArg(owner: Any, name: String): Any?` (throws `NoSuchMethodException`) and `readField(owner: Any, name: String): Any?` (null when missing), cached per `Class` in weak keys.
- `SettingsRow.insert(activity: Activity, label: CharSequence, icon: Drawable?): Boolean` ports `dev`'s `SettingsLayout`; the row is found again by its tag.

- [ ] Tests: account of a signed-in, signed-out, switching and half-loaded profile, as in `dev`'s `DouyinAccountReader` tests; `Members` finds inherited members and keeps two loaders apart; handler answers `NOT_READY` without an account.
- [ ] Hook `onCreate` of `DouYinSettingNewVersionActivity` and `SettingNewVersionActivity`, whichever exist; a missing row leaves the Intent entry working.
- [ ] Commit `feat(ui): open the settings from Douyin's settings page`.

### Task 4: Languages, categories, options

**Files:** `i18n/src/main/res/values-en/strings.xml`, `core/runtime/**/{annotation/Feature,config/ModuleConfig}.kt`, `core/host/**/resources/ModuleResources.kt`, `feature/api/**/{Options,FeatureDescriptor,runtime/*}.kt`, `ksp/**/{FeatureCollector,ModuleOutput,model/FeatureRules}.kt`, `ui/web/src/{components/Options,pages/Home,pages/Settings}.tsx`.

**Interfaces:**
- `UiLanguage.EN("en")`; `SYSTEM` maps `zh-Hant/TW/HK/MO` to Traditional, other `zh` to Simplified, everything else to English.
- `Category`: `FEED, PLAYBACK, QUALITY, VIDEO, GESTURES, DANMAKU, ADS, COMMENTS, CHAT, CHAT_EXTRAS, SHARING, PROFILE, PRIVACY, LAYOUT, WELLBEING, SYSTEM, OTHER`; the home page groups them under `section_video`, `section_social`, `section_app` as `dev` does.
- `@Feature(defaultEnabled: Boolean = false)`; `FeatureSettings.enabled: Boolean?`, null meaning "never switched".
- `EnumSetOption<E>` through `enumSetOption<E>(default: Set<E> = emptySet())`, kind `ENUM_SET`, JSON a list of names.

- [ ] Tests: language mapping; an option stored for a default-on feature keeps it on; `ENUM_SET` parses, rejects unknown names and round-trips; KSP generates its value keys.
- [ ] Commit `feat(feature): add default-on features and multi-choice options`.

### Task 5: Four features

**Files:** `query/**/defs/{GestureQueries,PlaybackQueries,AdQueries,ShareQueries}.kt`, `feature/**/{gestures/DisableDoubleTapLike,quality/ForceHighQuality,ads/SkipSplashAd,sharing/TrimSharePanel}.kt`, `stub/douyin/**/main/MainActivity.java`; tests beside them.

| ID | Proves | From `dev` |
|---|---|---|
| `gestures.disable_double_tap_like` | DexKit query, default on | `DisableDoubleTapDigg` |
| `quality.force_high` | `HostMethod`, argument and result rewriting | `ForceHighVideoQuality` |
| `ads.skip_splash` | `HostMethod` and a Stub through HybridClassLoader | `SkipSplashAd` |
| `sharing.trim_panel` | dependent queries and `EnumSetOption` | `TrimSharePanel` |

- [ ] Tests for each: the hooked method does what the old test expected; switched off, the host is untouched.
- [ ] Commit `feat(feature): bring back the first four features`.

### Task 6: Documents, CI and delivery

**Files:** `AGENTS.md`, `README.md`, `docs/*.md`, `.github/workflows/ci.yml`, `THIRD` party notices, `docs/testing-phase1.md`.

- [ ] Adapt fuckqq's design documents; nothing that is not implemented may be described as working.
- [ ] Release checks with a throwaway key in a scratch copy: `check` including `checkApkContents`, `checkInstaller`, `checkSignatureGuard`; record the size.
- [ ] Write the device checklist for the user; copy the debug APK to `artifacts/` (ignored).
- [ ] Commit `docs: describe the new architecture`.
