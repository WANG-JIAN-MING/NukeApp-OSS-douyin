import strings from "virtual:strings";
import { mount } from "../App";
import { BridgeFailure, type Bridge } from "../bridge/client";
import type { AppStatus, Diagnostics, Endpoints, Feature, FeatureOption, Json, LockReason, McpState, Queries, Settings } from "../bridge/protocol";

// A simulated module for `npm run dev`. Query parameters: theme=dark, lang=en, empty, fail, damaged, standalone, app=<state>, welcome, dev, alert, caution, and
// open=<text>|<text>…, which clicks the topmost button with each text in turn, or fills the field <label>=<value>; accent=rrggbb, and picture with blur, dim, card
// and cardblur for the look.
const query = new URLSearchParams(location.search);
const listeners = new Map<string, (params: unknown) => void>();
const notify = (method: string, params: unknown = {}) => setTimeout(() => listeners.get(method)?.(params));

const state = (query.get("app") ?? "ACTIVE") as AppStatus["state"];
let app: AppStatus = { state, framework: state === "NONE" ? null : "LSPosed 2.1.0", api: state === "NONE" ? null : 102, iconShown: true };

const base = { hotToggle: true, installed: false, restartRequired: false, hasRecords: false, options: [] as FeatureOption[], reasons: [] as LockReason[] };
const chain: LockReason[] = [
  { kind: "QUERY", subjectId: "message.RecallHandler", detail: "DEPENDENCY_FAILED" }, { kind: "QUERY", subjectId: "message.MsgRepo", detail: "AMBIGUOUS: 3 matches" },
];
let queries: Queries = {
  identity: "3f9a1c5e7b2d4860", total: 12, ok: 10, pending: 0, restartRequired: true, scan: { state: "IDLE", done: 0, total: 0, error: null },
  failed: [{ id: "message.RecallHandler", status: "DEPENDENCY_FAILED", reasons: chain }, { id: "message.MsgRepo", status: "AMBIGUOUS", reasons: chain.slice(1) }],
};
let features: Feature[] = query.has("empty") ? [] : [
  { ...base, id: "chat.auto_read", category: "chat", status: "AVAILABLE", enabled: true, installed: true, options: [
    { key: "only_groups", kind: "bool", default: false, value: true },
    { key: "delay", kind: "int", default: 3, value: 5, min: 0, max: 60 },
    { key: "mode", kind: "enum", default: "ALL", value: "ALL", values: ["ALL", "MENTIONS"] },
    { key: "marks", kind: "enum_set", default: [], value: ["RED"], values: ["RED", "GREEN", "BLUE"] },
    { key: "keywords", kind: "string_list", default: [], value: ["alpha", "beta"], maxItems: 5 },
    { key: "chats", kind: "peer_list", default: [], value: ["0:1:1:3", "0:1:1:99"], groups: true, maxItems: 50 },
    { key: "days", kind: "peer_numbers", default: [], value: ["*=7", "0:1:1:3=120"], groups: true, maxItems: 50, min: 0, max: 99999 },
  ] },
  { ...base, id: "chat.auto_pet_feed", category: "chat_extras", status: "AVAILABLE", enabled: true, hasRecords: true, options: [
    { key: "friends", kind: "peer_list", default: [], value: ["0:1:1:2"], groups: false, maxItems: 100 },
    { key: "food_id", kind: "string", default: "", value: "9", maxLength: 19 },
  ] },
  { ...base, id: "sharing.friend_groups", category: "sharing", status: "AVAILABLE", enabled: true, options: [
    { key: "groups", kind: "peer_groups", default: [], value: [{ name: "Climbing", peers: ["0:1:1:2", "0:1:1:3"], picture: "" }], maxItems: 20, maxPeers: 100 },
  ] },
  { ...base, id: "chat.keep_recalled", category: "chat", hotToggle: false, status: "AVAILABLE", enabled: true, restartRequired: true },
  { ...base, id: "sharing.trim_panel", category: "sharing", status: "LOCKED_QUERY", enabled: false, reasons: chain },
  { ...base, id: "feed.auto_like", category: "feed", status: "LOCKED_FAILURE", enabled: true },
  { ...base, id: "layout.hide_banner", category: "layout", status: "DISABLED", enabled: false },
  ...["playback", "quality", "video", "gestures", "danmaku", "ads", "comments", "chat_extras", "profile", "wellbeing", "system", "other"].map((category): Feature => ({ ...base, id: `${category}.sample`, category, status: "DISABLED", enabled: false })),
  { ...base, id: "privacy.hide_typing", category: "privacy", status: "PENDING", enabled: true },
];
let settings: Settings = { language: (query.get("lang") ?? "system") as Settings["language"], developerMode: query.has("dev"), haptics: false,
  theme: (query.get("theme") ?? "light") as Settings["theme"], accent: query.get("accent") && `#${query.get("accent")}`, recentAccents: ["#123456", "#FEDCBA"],
  backgroundBlur: Number(query.get("blur") ?? 0), backgroundDim: Number(query.get("dim") ?? 0), cardOpacity: Number(query.get("card") ?? 100), cardBlur: query.has("cardblur"),
  welcomed: !query.has("welcome"), hasBackground: query.has("picture") };
let diagnostics: Diagnostics = { safeMode: false, safeModeNextStart: false, failures: query.has("empty") ? [] : [{
  ownerType: "FEATURE", ownerId: "feed.auto_like", phase: "BEFORE_CALLBACK", errorClass: "java.lang.NoSuchMethodError", message: "x",
  stackTrace: `java.lang.NoSuchMethodError: ${"com.example.VeryLongClassName".repeat(6)}\n${"\tat a.b.C.d(C.kt:1)\n".repeat(30)}`,
  timestamp: Date.now(), hostVersion: "39.8.0", process: "com.ss.android.ugc.aweme",
}] };

const token = { allow: [], deny: [], callsPerMinute: 60, createdAt: Date.now(), valid: true, otherAccount: false };
let mcp: McpState = {
  enabled: true, running: true, error: null, port: 8722, lan: false, addresses: ["192.168.1.23"], safeMode: false, damaged: query.has("damaged"),
  destructive: [{ id: "group.dismiss", allowed: false }],
  tokens: query.has("empty") ? [] : [
    { ...token, id: "a1", name: "Claude", scopes: ["READ", "WRITE"], peers: [{ type: "GROUP", id: "12345" }], messageEvents: true, expiresAt: null },
    { ...token, id: "b2", name: "Script", scopes: ["READ"], peers: null, messageEvents: false, expiresAt: 1, valid: false },
    { ...token, id: "c3", name: "Old phone", scopes: ["READ"], peers: null, messageEvents: false, expiresAt: null, otherAccount: true },
  ],
};

const change = (id: string, f: (x: Feature) => Feature) => {
  features = features.map((x) => (x.id === id ? f(x) : x));
  notify("config.changed");
  return features.find((x) => x.id === id)!;
};

const face = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 46 46"><rect width="46" height="46" fill="#7c8cff"/><circle cx="23" cy="18" r="8" fill="#fff"/><circle cx="23" cy="44" r="15" fill="#fff"/></svg>`;
const hills = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 90 160"><defs><linearGradient id="a" x2="0" y2="1"><stop stop-color="#ff9a76"/><stop offset=".5" stop-color="#ffe3b0"/><stop offset="1" stop-color="#5aa9e6"/></linearGradient></defs><rect width="90" height="160" fill="url(#a)"/><circle cx="62" cy="38" r="12" fill="#fff"/><path d="M0 110 25 70 48 105 66 82 90 115V160H0Z" fill="#2d5f5d"/><path d="M0 130 30 108 60 132 90 118V160H0Z" fill="#17383a"/></svg>`;
const picture = `data:image/svg+xml,${encodeURIComponent(hills)}`;
const avatar = `data:image/svg+xml,${encodeURIComponent(face)}`;

const endpoints: { [E in keyof Endpoints]: (input: Endpoints[E][0]) => Endpoints[E][1] } = {
  "module.info.get": () => ({ version: "0.1.0", buildId: "dev", buildType: "mock" }),
  "module.account.get": () => (query.has("empty") ? { uid: null, nick: null, avatar: null } : { uid: "10001", nick: "Nuke", avatar }),
  "module.peers.list": () => {
    if (query.has("empty")) throw new BridgeFailure("NOT_READY", "The IM SDK is not logged in");
    return { peers: [{ id: "0:1:1:2", name: "Alice", group: false, streakDays: 12 }, { id: "0:1:1:3", name: "Bob", group: false, streakDays: 0 }, { id: "7001", name: "Family", group: true, streakDays: 0 }] };
  },
  "module.device.check": () => {
    if (query.has("damaged")) throw new BridgeFailure("INTERNAL", "java.lang.UnsatisfiedLinkError: dlopen failed: library \"libnuke_risk.so\" not found");
    const bad = query.has("alert");
    return {
      verdict: bad ? "ALERT" : query.has("caution") ? "CAUTION" : "TRUSTED",
      checks: [
        ...(bad ? [{ id: "frida", level: "ALERT" as const, detail: "Frida seen in the memory map, Frida seen in the thread names" }] : []),
        ...(query.has("caution") ? [{ id: "mounts", level: "WARN" as const, detail: "a system partition is an overlay" }] : []),
        { id: "maps_tools", level: "INFO", detail: "Xposed family, Magisk" }, { id: "bootloader", level: "INFO", detail: "bootloader is unlocked" },
        { id: "signature_path", level: "UNKNOWN", detail: "module library not loaded, libc matches" },
        { id: "debugger", level: "OK", detail: "no tracer attached" }, { id: "selinux", level: "OK", detail: "enforcing" },
      ],
      flags: [
        ...(bad ? [{ name: "FRIDA", kind: "HARD" as const, tripped: true }, { name: "HOOK_SURFACE", kind: "WEAK" as const, tripped: true }] : []),
        { name: "XPOSED", kind: "ENV", tripped: false }, { name: "MAGISK", kind: "ENV", tripped: false }, { name: "BOOT_UNLOCKED", kind: "ENV", tripped: false },
      ],
    };
  },
  "module.features.list": () => ({ features }),
  "module.features.records": () => ({ records: [
    { id: 3, time: Date.now(), title: "Alice", outcome: "DONE", detail: "Apple" },
    { id: 2, time: Date.now() - 3600_000, title: "Bob", outcome: "FAILED", detail: "There is no free food" },
    { id: 1, time: Date.now() - 86400_000, title: "Alice", outcome: "UNKNOWN", detail: "No answer within 30 s" },
  ] }),
  "pet.get": () => ({ foods: [{ id: "1", name: "Apple", price: 0 }, { id: "2", name: "Cake", price: 20 }] }),
  "module.features.set": ({ id, enabled }) => change(id, (x) => ({ ...x, enabled, installed: enabled, status: enabled ? "AVAILABLE" : "DISABLED" })),
  "module.options.set": ({ id, key, value }) => change(id, (x) => ({ ...x, options: x.options.map((o) => (o.key === key ? { ...o, value } as FeatureOption : o)) })),
  "module.settings.get": () => settings,
  "module.settings.set": (s) => {
    settings = { ...settings, ...s };
    if (s.theme) notify("ui.themeChanged", { theme: s.theme === "dark" ? "dark" : "light" });
    notify("i18n.changed");
    return settings;
  },
  "module.background.get": () => ({ data: picture }),
  "module.background.set": ({ data }) => { settings = { ...settings, hasBackground: data !== null }; return {}; },
  "module.config.export": () => ({ text: JSON.stringify({ version: 1, features }, null, 2) }),
  "module.config.import": () => { throw new BridgeFailure("INVALID_ARGUMENT", "config is not JSON"); },
  "module.diagnostics.get": () => diagnostics,
  "module.diagnostics.report": () => ({ info: "mock" as Json }),
  "module.failures.clear": () => { diagnostics = { ...diagnostics, failures: [] }; return {}; },
  "module.queries.get": () => queries,
  "module.capabilities.list": () => ({
    capabilities: [
      { id: "conversation.mark_read", kind: "CAPABILITY", risk: "WRITE", available: true, pending: false, reasons: [] },
      { id: "feed.like", kind: "CAPABILITY", risk: "WRITE", available: false, pending: false, reasons: [{ kind: "CAPABILITY", subjectId: "feed.like", detail: "No handler in this process" }] },
      { id: "message.received", kind: "EVENT", risk: "READ", available: true, pending: false, reasons: [] },
      { id: "message.send", kind: "CAPABILITY", risk: "WRITE", available: false, pending: true, reasons: [{ kind: "CAPABILITY", subjectId: "message.send", detail: null }, { kind: "QUERY", subjectId: "nt.SendMsg", detail: "PENDING" }] },
    ],
  }),
  "module.queries.rescan": () => {
    let done = 0;
    const step = () => {
      queries = { ...queries, scan: { ...queries.scan, state: done < 12 ? "RUNNING" : "FINISHED", done, total: 12 } };
      notify("queries.changed");
      if (done++ < 12) setTimeout(step, 250);
    };
    step();
    return {};
  },
  "module.data.clear": () => ({}),
  "module.safe_mode.set": ({ on }) => {
    diagnostics = { ...diagnostics, safeModeNextStart: on };
    return { safeModeNextStart: on, restartRequired: on };
  },
  "module.mcp.get": () => mcp,
  "module.mcp.set": ({ destructive, ...s }) => {
    mcp = { ...mcp, ...s, destructive: mcp.destructive.map((d) => (destructive ? { ...d, allowed: destructive.includes(d.id) } : d)) };
    return (mcp = { ...mcp, running: mcp.enabled });
  },
  "module.mcp.tokens.create": (spec) => {
    const id = Math.random().toString(16).slice(2, 14);
    mcp = { ...mcp, tokens: [...mcp.tokens, { ...token, ...spec, id }] };
    return { id, secret: `nuke_${id}_${"0123456789abcdef".repeat(4)}` };
  },
  "module.mcp.tokens.revoke": ({ id }) => { mcp = { ...mcp, tokens: mcp.tokens.filter((k) => k.id !== id) }; return {}; },
  "module.mcp.tokens.revoke_all": () => { mcp = { ...mcp, tokens: [] }; return {}; },
  "module.mcp.reset": () => (mcp = { ...mcp, damaged: false, enabled: false, running: false, tokens: [] }),
  "protocol.proto_encode": () => ({ bytes: "CAcSBHRleHQ=" }),
  "protocol.proto_decode": () => ({ message: { 1: 7, 2: "text", 6: { 100: { $varint: "7412345678901234567" } } } }),
  "protocol.im_send": () => ({ status: 0, error: null, body: "CAcSBHRleHQ=" }),
  "module.templates.get": () => ({ templates: [{ id: "essentials", features: Array(7).fill("") }, { id: "recommended", features: Array(22).fill("") }] }),
  "module.templates.apply": () => ({}),
  "module.link.open": () => ({}),
  "app.status.get": () => app,
  "app.icon.set": ({ shown }) => { app = { ...app, iconShown: shown }; return {}; },
  "app.export_apk": () => ({}),
  "app.open_host": () => { throw new BridgeFailure("NOT_FOUND", "The host is not installed"); },
};

const bridge = {
  async call(method: string, params: { id: keyof Endpoints; input: never }) {
    await new Promise((done) => setTimeout(done, 60));
    if (query.has("fail")) throw new BridgeFailure("TIMEOUT", "No answer to ui.init");
    if (method === "ui.init") {
      return {
        mode: query.has("standalone") ? "standalone" : "host", language: settings.language, strings: strings[settings.language === "system" ? "zh-Hans" : settings.language],
        theme: query.get("theme") ?? "light", insets: { top: 24, bottom: 16 },
        info: { version: "0.1.0", buildId: "0.1.0+1-2cab10d", buildType: "mock", loader: "ZYGISK", framework: "Zygisk/LSPlant", frameworkApi: 0, hostVersion: "39.8.0",
          zygiskRecord: "pre_ok\nartifacts_written\nclassloader_ok\nnatives_registered\nbootstrap_returned" },
      };
    }
    if (method === "ui.pickPicture") notify("ui.picturePicked", { data: picture });
    return method === "cap.call" ? endpoints[params.id](params.input) : null;
  },
  tell: (method: string, params: unknown) => console.info(method, JSON.stringify(params)),
  on(method: string, listener: (params: unknown) => void) {
    listeners.set(method, listener);
    return () => void listeners.delete(method);
  },
} as unknown as Bridge;

mount(bridge);
const click = (text: string) => {
  const [, label, value] = /^(.+?)=(.*)$/.exec(text) ?? [];
  const field = label && document.querySelector<HTMLInputElement | HTMLTextAreaElement>(`input[aria-label="${label}"], textarea[aria-label="${label}"]`);
  if (field) {
    // React only hears of a value that was not set through its own setter.
    Object.getOwnPropertyDescriptor(Object.getPrototypeOf(field) as object, "value")!.set!.call(field, value);
    return void field.dispatchEvent(new Event("input", { bubbles: true }));
  }
  const buttons = [...document.querySelectorAll("button")].reverse();
  (buttons.find((b) => b.textContent.includes(text)) ?? buttons.find((b) => b.getAttribute("aria-label") === text))?.click();
};
query.get("open")?.split("|").forEach((text, i) => setTimeout(click, 600 + i * 700, text));
addEventListener("keydown", (e) => e.key === "Escape" && notify("ui.back"));
