// The messages of docs/10 section 5 and the module.* endpoints. Keep in step with ManagementEndpoints.kt.

export type Json = null | boolean | number | string | Json[] | { [key: string]: Json };

export interface Insets { top: number; right: number; bottom: number; left: number }
export type Theme = "light" | "dark";

export interface ModuleInfo {
  version: string;
  buildId: string;
  buildType: string;
  loader?: string;
  framework?: string;
  frameworkApi?: number;
  hostVersion?: string;
  zygiskRecord?: string | null;
  safeMode?: boolean;
}

export interface InitResult {
  mode: "host" | "standalone";
  info: ModuleInfo;
  language: Language;
  strings: Record<string, string>;
  theme: Theme;
  insets: Partial<Insets>;
}

export type Language = "system" | "zh-Hans" | "zh-Hant" | "en";
export type FeatureStatus =
  | "AVAILABLE" | "PENDING" | "DISABLED" | "LOCKED_QUERY" | "LOCKED_DEPENDENCY" | "LOCKED_FAILURE" | "SAFE_MODE" | "NOT_IN_PROCESS";

export const isLocked = (status: FeatureStatus) => status.startsWith("LOCKED_");

interface OptionBase<K extends string, V> { key: string; kind: K; default: V; value: V }
export type FeatureOption =
  | OptionBase<"bool", boolean>
  | (OptionBase<"int", number> & { min: number; max: number })
  | (OptionBase<"string", string> & { maxLength: number })
  | (OptionBase<"enum", string> & { values: string[] })
  | (OptionBase<"enum_set", string[]> & { values: string[] })
  | (OptionBase<"string_list", string[]> & { maxItems: number })
  /** Ids of conversations; `groups` allows more than friends. */
  | (OptionBase<"peer_list", string[]> & { groups: boolean; maxItems: number })
  /** Entries are "id=number"; the id "*" stands for every other conversation. */
  | (OptionBase<"peer_numbers", string[]> & { groups: boolean; maxItems: number; min: number; max: number })
  | (OptionBase<"peer_groups", PeerGroup[]> & { maxItems: number; maxPeers: number });

/** Friends under a name, by the ids of the conversations. The picture is a data URL or empty. */
export type PeerGroup = { name: string; peers: string[]; picture: string };

export interface Feature {
  id: string;
  category: string;
  hotToggle: boolean;
  status: FeatureStatus;
  enabled: boolean;
  installed: boolean;
  restartRequired: boolean;
  /** Whether there is something in its history. */
  hasRecords: boolean;
  options: FeatureOption[];
  reasons: LockReason[];
}

/** Something that a feature did on its own; newest first. */
export interface HistoryEntry { id: number; time: number; title: string; outcome: "DONE" | "FAILED" | "UNKNOWN"; detail: string }

/** A food of a pet; free ones have the price 0. */
export interface Food { id: string; name: string; price: number }

/** One step from what is locked to the root of the problem. */
export interface LockReason { kind: string; subjectId: string; detail: string | null }

export interface Queries {
  identity: string | null;
  total: number;
  ok: number;
  pending: number;
  restartRequired: boolean;
  failed: { id: string; status: string; reasons: LockReason[] }[];
  scan: { state: "IDLE" | "RUNNING" | "FINISHED" | "FAILED"; done: number; total: number; error: string | null };
}

/** Something that features can do in Douyin, or an event they can hear. */
export interface Capability {
  id: string;
  kind: "CAPABILITY" | "EVENT";
  risk: "READ" | "WRITE" | "DESTRUCTIVE";
  available: boolean;
  /** Only a scan is missing. */
  pending: boolean;
  reasons: LockReason[];
}

export interface FailureRecord {
  ownerType: string;
  ownerId: string;
  phase: string;
  errorClass: string;
  message: string | null;
  stackTrace: string;
  timestamp: number;
  hostVersion: string;
  process: string;
}

export interface Diagnostics { failures: FailureRecord[]; safeMode: boolean; safeModeNextStart: boolean }
/** Of the page itself (UiSettings.kt). */
export interface Settings {
  language: Language;
  developerMode: boolean;
  /** A click vibrates. */
  haptics: boolean;
  theme: "system" | Theme;
  /** #RRGGBB; null is the default. */
  accent: string | null;
  recentAccents: string[];
  /** Pixels. */
  backgroundBlur: number;
  /** This and the next in percent. */
  backgroundDim: number;
  cardOpacity: number;
  cardBlur: boolean;
  /** The questions for new users were answered. */
  welcomed: boolean;
  /** Whether there is a picture behind the page; it has endpoints of its own. */
  readonly hasBackground: boolean;
}

/** Who is logged in, or nulls. The avatar is a data URL. */
export interface Account { uid: string | null; nick: string | null; avatar: string | null }

/**
 * Whether a framework loads the module, as the module's own app sees it (Activation.kt). STALE: Douyin still runs another build;
 * UNSUPPORTED: it does not run as 64-bit ARM. Zygisk cannot be seen, so NONE does not mean that nothing loads it.
 */
export interface AppStatus {
  state: "ACTIVE" | "STALE" | "UNSUPPORTED" | "OUT_OF_SCOPE" | "NONE";
  framework: string | null;
  api: number | null;
  iconShown: boolean;
}

/** A request to Douyin's message servers. With a tag `body` is only the field of that number in RequestBody. */
export interface ImRequest { cmd: number; body: string; bodyTag?: number; inboxType: number }
/** Status 0 is success; null when the answer has none. */
export interface ImAnswer { status: number | null; error: string | null; body: string }

export interface Template { id: string; features: string[] }

/** A friend or a group, by the id of the conversation. */
export interface PeerEntry { id: string; name: string; group: boolean; /** 0 without a streak. */ streakDays: number }

export type DeviceLevel = "ALERT" | "WARN" | "INFO" | "UNKNOWN" | "OK";
export type FlagKind = "HARD" | "WEAK" | "ENV" | "NOTE";
/** What the check of the device and the process found (DeviceCheck.kt), the worst first. Details are in English. */
export interface DeviceReport {
  verdict: "TRUSTED" | "CAUTION" | "ALERT" | "UNKNOWN";
  checks: { id: string; level: DeviceLevel; detail: string }[];
  flags: { name: string; kind: FlagKind; tripped: boolean }[];
}

export type Scope = "READ" | "WRITE" | "DESTRUCTIVE" | "ADMIN";
export interface Peer { type: "FRIEND" | "GROUP" | "TEMP"; id: string }
export interface TokenSpec {
  name: string;
  scopes: Scope[];
  /** Null means every conversation. */
  peers: Peer[] | null;
  messageEvents: boolean;
  /** Milliseconds since the epoch; null means never. */
  expiresAt: number | null;
}
export interface Token extends TokenSpec { id: string; allow: string[]; deny: string[]; callsPerMinute: number; createdAt: number; valid: boolean; otherAccount: boolean }
export interface McpSettings { enabled: boolean; port: number; lan: boolean }
export interface McpState extends McpSettings {
  running: boolean;
  error: string | null;
  /** Where other devices find this one. */
  addresses: string[];
  safeMode: boolean;
  damaged: boolean;
  destructive: { id: string; allowed: boolean }[];
  tokens: Token[];
}
type Empty = Record<string, never>;

/** Endpoint id to [input, output]. */
export interface Endpoints {
  "module.info.get": [Empty, ModuleInfo];
  "module.account.get": [Empty, Account];
  "module.peers.list": [Empty, { peers: PeerEntry[] }];
  "module.device.check": [Empty, DeviceReport];
  /** Sets of features for new users. Applying one only switches on. */
  "module.templates.get": [Empty, { templates: Template[] }];
  "module.templates.apply": [{ id: string }, Empty];
  "module.link.open": [{ link: "source" | "channel" }, Empty];
  "module.features.list": [Empty, { features: Feature[] }];
  "module.features.records": [{ id: string }, { records: HistoryEntry[] }];
  "module.features.set": [{ id: string; enabled: boolean }, Feature];
  "module.options.set": [{ id: string; key: string; value: Json }, Feature];
  "module.settings.get": [Empty, Settings];
  "module.settings.set": [Partial<Settings>, Settings];
  /** A data URL. */
  "module.background.get": [Empty, { data: string | null }];
  "module.background.set": [{ data: string | null }, Empty];
  "module.config.export": [Empty, { text: string }];
  "module.config.import": [{ text: string }, Empty];
  "module.diagnostics.get": [Empty, Diagnostics];
  "module.diagnostics.report": [Empty, Record<string, Json>];
  "module.failures.clear": [{ ownerType?: string; ownerId?: string }, Empty];
  "module.queries.get": [Empty, Queries];
  "module.capabilities.list": [Empty, { capabilities: Capability[] }];
  "module.queries.rescan": [Empty, Empty];
  "module.data.clear": [Empty, Empty];
  "module.safe_mode.set": [{ on: boolean }, { safeModeNextStart: boolean; restartRequired: boolean }];
  "module.mcp.get": [Empty, McpState];
  "module.mcp.set": [Partial<McpSettings> & { destructive?: string[] }, McpState];
  "module.mcp.tokens.create": [TokenSpec, { id: string; secret: string }];
  "module.mcp.tokens.revoke": [{ id: string }, Empty];
  "module.mcp.tokens.revoke_all": [Empty, Empty];
  "module.mcp.reset": [Empty, McpState];
  /** From here on capabilities; there are more, but the page needs no others yet. Bytes are Base64. */
  "pet.get": [{ peer: Peer }, { foods: Food[] }];
  "protocol.im_send": [ImRequest, ImAnswer];
  "protocol.proto_encode": [{ message: unknown }, { bytes: string }];
  "protocol.proto_decode": [{ bytes: string }, { message: unknown }];
  /** The module's own app only. */
  "app.status.get": [Empty, AppStatus];
  "app.icon.set": [{ shown: boolean }, Empty];
  "app.open_host": [Empty, Empty];
  "app.export_apk": [Empty, Empty];
}

/** Method to [params, result]. */
export interface Methods {
  "ui.init": [Empty, InitResult];
  "ui.close": [Empty, null];
  "ui.toast": [{ key: string }, null];
  /** ui.picturePicked has the answer: `data` is a data URL, and nothing is there when the user chose nothing. */
  "ui.pickPicture": [{ side: number }, null];
  /** Starts Douyin again, so the page is gone after it. */
  "ui.restart": [Empty, null];
  "cap.list": [Empty, { id: string; effect: "READ" | "WRITE" }[]];
  "cap.call": [{ id: string; input: unknown }, unknown];
}

export type Notification = "ui.back" | "ui.picturePicked" | "ui.themeChanged" | "ui.insetsChanged" | "i18n.changed" | "config.changed" | "queries.changed" | "status.changed";
