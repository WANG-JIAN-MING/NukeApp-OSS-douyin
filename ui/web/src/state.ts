import { type Bridge, BridgeFailure, endpoint } from "./bridge/client";
import type { Account, AppStatus, Capability, DeviceReport, Diagnostics, Endpoints, Feature, FeatureOption, Food, HistoryEntry, ImAnswer, ImRequest, Insets, Json, Language, McpSettings, McpState, ModuleInfo, PeerEntry, Queries, Settings, Template, Theme, TokenSpec } from "./bridge/protocol";
import type { StringKey } from "./i18n/keys.gen";

export interface Notice { kind: "info" | "error"; key: StringKey; detail?: string }

export interface AppState {
  phase: "loading" | "ready" | "failed";
  error: string;
  mode: "host" | "standalone";
  info: ModuleInfo;
  strings: Record<string, string>;
  theme: Theme;
  insets: Partial<Insets>;
  features: Feature[] | null;
  diagnostics: Diagnostics | null;
  settings: Settings | null;
  /** The picture behind the page, as a data URL. */
  background: string | null;
  queries: Queries | null;
  capabilities: Capability[] | null;
  /** Loaded when its page opens. */
  mcp: McpState | null;
  /** Null until it is known, or if it cannot be. */
  account: Account | null;
  /** In the module's own app only. */
  app: AppStatus | null;
  notice: Notice | null;
  /** The page is about to close, and something new waits for a restart. */
  leaving: boolean;
  /** A raw request is under way. */
  sending: boolean;
}

export const describe = (e: unknown): string =>
  e instanceof BridgeFailure ? `${e.code}: ${e.message}` : e instanceof Error ? e.message : String(e);

/** Runs [action] at most once at a time; calls meanwhile lead to one more run. */
function coalesced(action: () => Promise<void>): () => void {
  let running = false;
  let again = false;
  return () => {
    again = true;
    if (running) return;
    running = true;
    void (async () => {
      while (again) {
        again = false;
        await action();
      }
      running = false;
    })();
  };
}

/** The page's state. Changes to a feature show at once, run one after another and end with what is stored. */
export class Store {
  private state: AppState = {
    phase: "loading", error: "", mode: "host", info: { version: "", buildId: "", buildType: "" }, strings: {}, theme: "light",
    insets: {}, features: null, diagnostics: null, settings: null, background: null, queries: null, capabilities: null, mcp: null, account: null, app: null, notice: null, leaving: false, sending: false,
  };
  private readonly subscribers = new Set<() => void>();
  private readonly queues = new Map<string, { tail: Promise<void>; waiting: number }>();
  /** Changes of anything but features that are under way. */
  private readonly changes = new Set<Promise<void>>();
  private readonly layers: (() => void)[] = [];
  /** What waited for a restart when the page opened; the user knows about that. */
  private waiting = new Set<string>();

  constructor(private readonly bridge: Bridge) {}

  get = (): AppState => this.state;

  subscribe = (f: () => void): (() => void) => {
    this.subscribers.add(f);
    return () => void this.subscribers.delete(f);
  };

  private set(patch: Partial<AppState>) {
    this.state = { ...this.state, ...patch };
    this.subscribers.forEach((f) => f());
  }

  async start(): Promise<void> {
    this.bridge.on("ui.back", () => this.back());
    this.bridge.on("ui.themeChanged", (p) => this.set({ theme: (p as { theme: Theme }).theme }));
    this.bridge.on("ui.insetsChanged", (p) => this.set({ insets: p as Insets }));
    this.bridge.on("i18n.changed", () => void this.attempt(() => this.loadInit()));
    this.bridge.on("config.changed", () => void this.attempt(async () => {
      await Promise.all([this.state.mode === "host" && this.loadFeatures(), this.loadSettings()]);
    }));
    this.bridge.on("status.changed", coalesced(() => this.attempt(() => this.loadApp())));
    this.bridge.on("queries.changed", coalesced(() => this.attempt(async () => {
      await this.loadQueries();
      // Features follow the results only once the scan has ended.
      if (this.state.queries?.scan.state !== "RUNNING") {
        await Promise.all([this.loadFeatures(), this.loadDiagnostics(), this.loadCapabilities()]);
      }
    })));
    try {
      await this.loadInit();
    } catch (e) {
      this.set({ phase: "failed", error: describe(e) });
      return;
    }
    if (this.state.mode === "host") {
      await this.reload();
      this.waiting = this.waitingNow();
    } else await Promise.all([this.attempt(() => this.loadSettings()), this.attempt(() => this.loadApp())]);
    this.set({ phase: "ready" });
  }

  /** Loads each part on its own: diagnostics must open even when another part fails. */
  async reload(): Promise<void> {
    await Promise.all([
      this.attempt(() => this.loadFeatures()), this.attempt(() => this.loadDiagnostics()), this.attempt(() => this.loadSettings()),
      this.attempt(() => this.loadQueries()), this.attempt(() => this.loadCapabilities()),
      this.loadAccount(),
    ]);
  }

  /** It is only shown, so a failure is not worth a message. */
  private async loadAccount() {
    try {
      this.set({ account: await endpoint(this.bridge, "module.account.get", {}) });
    } catch {
      this.set({ account: null });
    }
  }

  /** What was clicked moves in any case; this is for the hand, if the user wants it. */
  vibrate = (toggle: boolean) => {
    if (this.state.settings?.haptics) this.bridge.tell("ui.haptic", { toggle });
  };

  private async loadInit() {
    const { mode, info, strings, theme, insets } = await this.bridge.call("ui.init", {});
    this.set({ mode, info, strings, theme, insets });
  }

  private async loadApp() {
    this.set({ app: await endpoint(this.bridge, "app.status.get", {}) });
  }

  refreshApp = () => this.attempt(() => this.loadApp());

  showIcon(shown: boolean): Promise<void> {
    return this.attempt(async () => {
      await endpoint(this.bridge, "app.icon.set", { shown });
      await this.loadApp();
    });
  }

  openLink(link: "source" | "channel"): Promise<void> {
    return this.attempt(async () => void (await endpoint(this.bridge, "module.link.open", { link })));
  }

  private async loadFeatures() {
    const { features } = await endpoint(this.bridge, "module.features.list", {});
    this.set({ features: features.map((f) => (this.queues.has(f.id) ? (this.state.features?.find((o) => o.id === f.id) ?? f) : f)) });
  }

  private async loadDiagnostics() {
    this.set({ diagnostics: await endpoint(this.bridge, "module.diagnostics.get", {}) });
  }

  private async loadQueries() {
    this.set({ queries: await endpoint(this.bridge, "module.queries.get", {}) });
  }

  private async loadCapabilities() {
    this.set({ capabilities: (await endpoint(this.bridge, "module.capabilities.list", {})).capabilities });
  }

  /** Progress and results arrive as "queries.changed". */
  rescan(): Promise<void> {
    return this.attempt(async () => void (await endpoint(this.bridge, "module.queries.rescan", {})));
  }

  private async loadSettings() {
    const settings = await endpoint(this.bridge, "module.settings.get", {});
    this.set({ settings });
    if (!settings.hasBackground) this.set({ background: null });
    else if (this.state.background === null) this.set({ background: (await endpoint(this.bridge, "module.background.get", {})).data });
  }

  setEnabled(id: string, enabled: boolean) {
    this.patch(id, (f) => ({ ...f, enabled }));
    this.enqueue(id, "module.features.set", { id, enabled });
  }

  setOption(id: string, key: string, value: Json) {
    this.patch(id, (f) => ({ ...f, options: f.options.map((o) => (o.key === key ? ({ ...o, value } as FeatureOption) : o)) }));
    this.enqueue(id, "module.options.set", { id, key, value });
  }

  private patch(id: string, change: (f: Feature) => Feature) {
    this.set({ features: this.state.features?.map((f) => (f.id === id ? change(f) : f)) ?? null });
  }

  private enqueue<E extends "module.features.set" | "module.options.set">(id: string, name: E, input: Endpoints[E][0]) {
    const queue = this.queues.get(id) ?? { tail: Promise.resolve(), waiting: 0 };
    this.queues.set(id, queue);
    queue.waiting++;
    queue.tail = queue.tail.then(async () => {
      let stored: Feature | null = null;
      let error: unknown;
      try {
        stored = (await endpoint(this.bridge, name, input)) as Feature;
      } catch (e) {
        error = e;
      }
      queue.waiting--;
      // A later change of the same feature is already on screen; its answer settles both.
      if (queue.waiting === 0) this.queues.delete(id);
      if (stored) {
        const settled = stored;
        if (queue.waiting === 0) this.patch(id, () => settled);
      } else {
        this.set({ notice: { kind: "error", key: "web_save_failed", detail: describe(error) } });
        if (queue.waiting === 0) await this.attempt(() => this.loadFeatures());
      }
    });
  }

  setSettings(change: Partial<Settings>): Promise<void> {
    return this.change(async () => this.set({ settings: await endpoint(this.bridge, "module.settings.set", change) }));
  }

  /** Shows `change` until the next answer; for what is being dragged. */
  preview(change: Partial<Settings>) {
    if (this.state.settings) this.set({ settings: { ...this.state.settings, ...change } });
  }

  /** Null takes the picture away. */
  setBackground(background: string | null): Promise<void> {
    return this.change(async () => {
      await endpoint(this.bridge, "module.background.set", { data: background });
      this.set({ background });
      this.preview({ hasBackground: background !== null });
    });
  }

  /** Asks for a picture for the background; one side of the screen has at most `side` pixels. */
  chooseBackground(side: number): Promise<void> {
    return this.attempt(async () => {
      const picture = await this.pickPicture(side);
      if (picture !== null) await this.setBackground(picture);
    });
  }

  setLanguage = (language: Language) => this.setSettings({ language });

  clearFailures(owner: { ownerType: string; ownerId: string } | null): Promise<void> {
    return this.attempt(async () => {
      await endpoint(this.bridge, "module.failures.clear", owner ?? {});
      await Promise.all([this.loadDiagnostics(), this.loadFeatures(), this.loadCapabilities()]);
    });
  }

  setSafeMode(on: boolean): Promise<void> {
    return this.change(async () => {
      await endpoint(this.bridge, "module.safe_mode.set", { on });
      await this.loadDiagnostics();
    });
  }

  async exportConfig(): Promise<string | null> {
    let text: string | null = null;
    await this.attempt(async () => void ({ text } = await endpoint(this.bridge, "module.config.export", {})));
    return text;
  }

  /** True when the backup was applied. */
  async importConfig(text: string): Promise<boolean> {
    let done = false;
    await this.change(async () => {
      await endpoint(this.bridge, "module.config.import", { text });
      await Promise.all([this.loadFeatures(), this.loadSettings()]);
      done = true;
      this.notify("web_import_done");
    });
    return done;
  }

  async report(): Promise<string | null> {
    let text: string | null = null;
    await this.attempt(async () => { text = JSON.stringify(await endpoint(this.bridge, "module.diagnostics.report", {}), null, 2); });
    return text;
  }

  /** What was found, or why nothing was. */
  async checkDevice(): Promise<DeviceReport | string> {
    try {
      return await endpoint(this.bridge, "module.device.check", {});
    } catch (e) {
      return describe(e);
    }
  }

  async openHost(): Promise<void> {
    try {
      await endpoint(this.bridge, "app.open_host", {});
    } catch (e) {
      const missing = e instanceof BridgeFailure && e.code === "NOT_FOUND";
      this.set({ notice: missing ? { kind: "error", key: "web_host_missing" } : { kind: "error", key: "web_action_failed", detail: describe(e) } });
    }
  }

  exportApk(): Promise<void> {
    return this.attempt(async () => { await endpoint(this.bridge, "app.export_apk", {}); });
  }

  /** Friends and groups; throws when Douyin does not give them. */
  async loadPeers(): Promise<PeerEntry[]> {
    return (await endpoint(this.bridge, "module.peers.list", {})).peers;
  }

  /** What a feature did on its own; throws when that cannot be read. */
  async loadHistory(id: string): Promise<HistoryEntry[]> {
    return (await endpoint(this.bridge, "module.features.records", { id })).records;
  }

  /** Lets the user choose a picture and gives it as a data URL, at most `side` pixels wide and high; null when none was chosen. */
  pickPicture(side: number): Promise<string | null> {
    return new Promise((resolve, reject) => {
      const stop = this.bridge.on("ui.picturePicked", (params) => {
        stop();
        const { data, error } = params as { data?: string; error?: string };
        if (error) reject(new BridgeFailure("INTERNAL", error));
        else resolve(data ?? null);
      });
      this.bridge.call("ui.pickPicture", { side }).catch((e: unknown) => {
        stop();
        reject(e);
      });
    });
  }

  /** The foods that a pet shared with one of these friends takes; null when nobody shares one. Throws when Douyin does not tell. */
  async loadFoods(friends: string[]): Promise<Food[] | null> {
    for (const id of friends) {
      try {
        return (await endpoint(this.bridge, "pet.get", { peer: { type: "FRIEND", id } })).foods;
      } catch (e) {
        if (!(e instanceof BridgeFailure && e.code === "NOT_FOUND")) throw e;
      }
    }
    return null;
  }

  loadMcp(): Promise<void> {
    return this.attempt(async () => this.set({ mcp: await endpoint(this.bridge, "module.mcp.get", {}) }));
  }

  setMcp(change: Partial<McpSettings> & { destructive?: string[] }): Promise<void> {
    return this.change(async () => this.set({ mcp: await endpoint(this.bridge, "module.mcp.set", change) }));
  }

  resetMcp(): Promise<void> {
    return this.change(async () => this.set({ mcp: await endpoint(this.bridge, "module.mcp.reset", {}) }));
  }

  /** The secret, which nobody can read again; null when the token was not created. */
  async createToken(spec: TokenSpec): Promise<string | null> {
    let secret: string | null = null;
    await this.attempt(async () => void ({ secret } = await endpoint(this.bridge, "module.mcp.tokens.create", spec)));
    if (secret !== null) await this.loadMcp();
    return secret;
  }

  /** Null revokes all. True when it worked. */
  async revokeToken(id: string | null): Promise<boolean> {
    let done = false;
    await this.attempt(async () => {
      if (id === null) await endpoint(this.bridge, "module.mcp.tokens.revoke_all", {});
      else await endpoint(this.bridge, "module.mcp.tokens.revoke", { id });
      done = true;
    });
    // Also after a failure: the token no longer works although it could not be deleted.
    await this.loadMcp();
    return done;
  }

  /** True when the data was cleared. */
  async clearData(): Promise<boolean> {
    let done = false;
    await this.change(async () => {
      await endpoint(this.bridge, "module.data.clear", {});
      done = true;
      this.notify("web_clear_data_done");
      await this.reload();
    });
    return done;
  }

  notify(key: StringKey) {
    this.set({ notice: { kind: "info", key } });
  }

  dismissNotice = () => this.set({ notice: null });

  /** Runs `action`; a failure becomes a notice. */
  private async attempt(action: () => Promise<void>): Promise<void> {
    try {
      await action();
    } catch (e) {
      this.set({ notice: { kind: "error", key: "web_action_failed", detail: describe(e) } });
    }
  }

  /** Like attempt, for what is stored; the page does not close before it is. */
  private change(action: () => Promise<void>): Promise<void> {
    const change = this.attempt(action).finally(() => this.changes.delete(change));
    this.changes.add(change);
    return change;
  }

  /** Failures are not announced, so whoever shows them asks. */
  refreshDiagnostics(): Promise<void> {
    return this.attempt(() => this.loadDiagnostics());
  }

  /** Registers something that back closes first. Returns the function that removes it. */
  pushLayer = (close: () => void): (() => void) => {
    this.layers.push(close);
    return () => {
      const i = this.layers.indexOf(close);
      if (i >= 0) this.layers.splice(i, 1);
    };
  };

  private back() {
    // The keyboard may be gone while a field still has the focus; leaving the field saves it.
    if (typeof document !== "undefined") (document.activeElement as HTMLElement | null)?.blur();
    const layer = this.layers[this.layers.length - 1];
    if (layer) layer();
    else this.close();
  }

  private waitingNow(): Set<string> {
    const { features, diagnostics: d } = this.state;
    const now = new Set(features?.filter((f) => f.restartRequired).map((f) => f.id));
    if (d && d.safeMode !== d.safeModeNextStart) now.add("safe mode");
    return now;
  }

  /** Runs `then` once changes that are under way have reached the storage, or after a second. */
  private saved(then: () => void) {
    if (this.queues.size === 0 && this.changes.size === 0) return then();
    const all = Promise.all([...this.changes, ...[...this.queues.values()].map((q) => q.tail)]);
    void Promise.race([all, new Promise((done) => setTimeout(done, 1000))]).then(then);
  }

  /** Closes the page. If something that was changed here needs a restart, it asks about that first, once. */
  close = () => this.saved(() => {
    const fresh = [...this.waitingNow()].some((id) => !this.waiting.has(id));
    if (fresh && !this.state.leaving) this.set({ leaving: true });
    else void this.bridge.call("ui.close", {}).catch(() => undefined);
  });

  /** Nothing comes after it, unless it did not work. */
  async restart(): Promise<void> {
    await new Promise<void>((done) => this.saved(done));
    await this.attempt(async () => {
      await this.bridge.call("ui.restart", {});
      await new Promise((done) => setTimeout(done, 3000));
      this.set({ notice: { kind: "error", key: "web_restart_failed" } });
    });
  }

  /** Protobuf for a message written as JSON; throws what is wrong with it. */
  async encode(message: unknown): Promise<string> {
    return (await endpoint(this.bridge, "protocol.proto_encode", { message })).bytes;
  }

  /** Protobuf as JSON; null when it is none. */
  async decode(bytes: string): Promise<unknown> {
    try {
      return (await endpoint(this.bridge, "protocol.proto_decode", { bytes })).message;
    } catch {
      return null;
    }
  }

  /** Sends a raw request once. Null while another one is under way, which it does not disturb; else the answer, or why there is none. */
  async sendRequest(request: ImRequest): Promise<ImAnswer | string | null> {
    if (this.state.sending) return null;
    this.set({ sending: true });
    try {
      return await endpoint(this.bridge, "protocol.im_send", request);
    } catch (e) {
      return describe(e);
    } finally {
      this.set({ sending: false });
    }
  }

  /** Those that new users are offered; none when they cannot be read. */
  async loadTemplates(): Promise<Template[]> {
    let templates: Template[] = [];
    await this.attempt(async () => void ({ templates } = await endpoint(this.bridge, "module.templates.get", {})));
    return templates;
  }

  applyTemplate(id: string): Promise<void> {
    return this.change(async () => {
      await endpoint(this.bridge, "module.templates.apply", { id });
      await this.loadFeatures();
    });
  }
}
