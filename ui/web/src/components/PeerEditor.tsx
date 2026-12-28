import { useEffect, useState } from "react";
import type { FeatureOption, PeerEntry } from "../bridge/protocol";
import { useApp } from "../context";
import { CheckRow, Dialog, Group, Row, TextField } from "../nukeui";
import { describe } from "../state";
import { type EditorProps, useTexts } from "./Options";

type PeerOption = Extract<FeatureOption, { kind: "peer_list" }>;
type PeerNumbersOption = Extract<FeatureOption, { kind: "peer_numbers" }>;

/** What to show: the chosen ones first, those that Douyin does not list any more among them. */
export function peerRows(peers: PeerEntry[], first: string[], groups: boolean, search: string): (PeerEntry & { known: boolean })[] {
  const byId = new Map(peers.map((p) => [p.id, p]));
  const needle = search.trim().toLowerCase();
  const chosen = first.map((id) => {
    const peer = byId.get(id);
    return peer ? { ...peer, known: true } : { id, name: id, group: !id.includes(":"), streakDays: 0, known: false };
  });
  const others = peers.filter((p) => !first.includes(p.id) && (groups || !p.group)).map((p) => ({ ...p, known: true }));
  return [...chosen, ...others].filter((p) => p.name.toLowerCase().includes(needle));
}

const SHOWN = 200;

/** The user's friends and groups, and the rows for what may go wrong with them. */
function usePeers() {
  const { store, t } = useApp();
  const [peers, setPeers] = useState<PeerEntry[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const load = () => {
    setError(null);
    store.loadPeers().then(setPeers, (e: unknown) => setError(describe(e)));
  };
  useEffect(load, [store]);
  const notice = error !== null ? <Row title={t("web_load_failed")} subtitle={`${t("web_peers_failed")} ${error}`} onClick={load} />
    : peers === null && <Row title={t("web_peers_loading")} />;
  return { peers: peers ?? [], notice };
}

function useAbout() {
  const { t } = useApp();
  return (p: PeerEntry & { known: boolean }) =>
    !p.known ? t("web_peers_unknown") : p.group ? t("web_peers_group") : p.streakDays > 0 && t("web_peers_streak", p.streakDays);
}

const Search = ({ value, onChange }: { value: string; onChange(value: string): void }) => {
  const { t } = useApp();
  return <TextField label={t("web_peers_search")} placeholder={t("web_peers_search")} icon="search" value={value} onChange={onChange} clear={t("web_clear")} />;
};

/** Ticks friends and groups; what is chosen comes in the order of ticking. */
export function PeerPicker({ chosen, groups, limit, onChange }: { chosen: string[]; groups: boolean; limit: number; onChange(chosen: string[]): void }) {
  const { t } = useApp();
  const { peers, notice } = usePeers();
  const about = useAbout();
  const [search, setSearch] = useState("");
  // The chosen ones stand where they were when this opened, so that no row moves under the finger.
  const [first] = useState(chosen);
  const rows = peerRows(peers, first, groups, search);
  const toggle = (id: string, on: boolean) => onChange(on ? [...chosen, id] : chosen.filter((x) => x !== id));
  return (
    <>
      <Search value={search} onChange={setSearch} />
      <Group>
        {notice}
        {rows.slice(0, SHOWN).map((p) => <CheckRow key={p.id} title={p.name} subtitle={about(p)} on={chosen.includes(p.id)} onChange={(on) => toggle(p.id, on)} />)}
      </Group>
      <p className={`nk-hint ${chosen.length > limit ? "wrong" : ""}`}>{rows.length > SHOWN ? t("web_peers_more", rows.length - SHOWN) : t("web_peers_limit", limit)}</p>
    </>
  );
}

export function PeerEditor({ featureId, option, onChange, onClose }: EditorProps<PeerOption>) {
  const { t } = useApp();
  const { title, subtitle } = useTexts(featureId, option);
  const [chosen, setChosen] = useState(option.value);
  const same = chosen.length === option.value.length && chosen.every((id) => option.value.includes(id));
  const tooMany = chosen.length > option.maxItems;
  return (
    <Dialog
      title={title} onClose={onClose}
      actions={[{ text: t("web_cancel") }, { text: t("web_confirm"), tone: "accent", disabled: same || tooMany, run: () => onChange(chosen) }]}
    >
      {subtitle && <p className="nk-hint">{subtitle}</p>}
      <PeerPicker chosen={chosen} groups={option.groups} limit={option.maxItems} onChange={setChosen} />
    </Dialog>
  );
}

const EVERY = "*";

/** Splits "id=number" entries. */
export const numbersOf = (entries: string[]): Record<string, string> =>
  Object.fromEntries(entries.map((e) => [e.slice(0, e.lastIndexOf("=")), e.slice(e.lastIndexOf("=") + 1)]));

/** The entries for what was typed; null when some of it is no number in the range. Empty means none. */
export function entriesOf(numbers: Record<string, string>, min: number, max: number): string[] | null {
  const filled = Object.entries(numbers).map(([id, text]) => [id, text.trim()] as const).filter(([, text]) => text !== "");
  return filled.every(([, text]) => isNumber(text, min, max)) ? filled.map(([id, text]) => `${id}=${Number(text)}`) : null;
}

const isNumber = (text: string, min: number, max: number) => /^\d+$/.test(text) && Number(text) >= min && Number(text) <= max;

/** Takes a number for each conversation, and one for the rest. */
export function PeerNumbersEditor({ featureId, option, onChange, onClose }: EditorProps<PeerNumbersOption>) {
  const { t } = useApp();
  const { title, subtitle } = useTexts(featureId, option);
  const { peers, notice } = usePeers();
  const about = useAbout();
  const [numbers, setNumbers] = useState(() => numbersOf(option.value));
  const [search, setSearch] = useState("");
  const entries = entriesOf(numbers, option.min, option.max);
  const wrong = entries === null || entries.length > option.maxItems;
  const same = entries !== null && [...entries].sort().join() === [...option.value].sort().join();
  const first = Object.keys(numbersOf(option.value)).filter((id) => id !== EVERY);
  const rows = peerRows(peers, first, option.groups, search);
  const field = (id: string, name: string, keep: string) => (
    <div className="nk-number">
      <TextField
        label={name} value={numbers[id] ?? ""} placeholder={keep} inputMode="numeric" onChange={(text) => setNumbers((all) => ({ ...all, [id]: text }))}
        wrong={!!numbers[id]?.trim() && !isNumber(numbers[id].trim(), option.min, option.max)}
      />
    </div>
  );
  return (
    <Dialog
      title={title} onClose={onClose}
      actions={[{ text: t("web_cancel") }, { text: t("web_confirm"), tone: "accent", disabled: same || wrong, run: () => onChange(entries!) }]}
    >
      {subtitle && <p className="nk-hint">{subtitle}</p>}
      <Search value={search} onChange={setSearch} />
      <Group>
        <Row title={t("web_peers_every")} tail={field(EVERY, t("web_peers_every"), t("web_peers_keep"))} />
        {notice}
        {rows.slice(0, SHOWN).map((p) => <Row key={p.id} title={p.name} subtitle={about(p)} tail={field(p.id, p.name, numbers[EVERY]?.trim() || t("web_peers_keep"))} />)}
      </Group>
      <p className={`nk-hint ${wrong ? "wrong" : ""}`}>
        {rows.length > SHOWN ? t("web_peers_more", rows.length - SHOWN) : t("web_peers_number_range", option.min, option.max)}
      </p>
    </Dialog>
  );
}
