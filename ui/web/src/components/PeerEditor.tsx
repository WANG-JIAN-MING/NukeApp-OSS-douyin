import { useEffect, useState } from "react";
import type { FeatureOption, PeerEntry } from "../bridge/protocol";
import { useApp } from "../context";
import { CheckRow, Dialog, Group, Row, TextField } from "../nukeui";
import { describe } from "../state";
import { type EditorProps, useTexts } from "./Options";

type PeerOption = Extract<FeatureOption, { kind: "peer_list" }>;

/** What to show: the chosen ones first, those that Douyin does not list any more among them. */
export function peerRows(peers: PeerEntry[], first: string[], groups: boolean, search: string): (PeerEntry & { known: boolean })[] {
  const byId = new Map(peers.map((p) => [p.id, p]));
  const needle = search.trim().toLowerCase();
  const chosen = first.map((id) => {
    const peer = byId.get(id);
    return peer ? { ...peer, known: true } : { id, name: id, group: !id.includes(":"), known: false };
  });
  const others = peers.filter((p) => !first.includes(p.id) && (groups || !p.group)).map((p) => ({ ...p, known: true }));
  return [...chosen, ...others].filter((p) => p.name.toLowerCase().includes(needle));
}

const SHOWN = 200;

/** Ticks friends and groups. */
export function PeerEditor({ featureId, option, onChange, onClose }: EditorProps<PeerOption>) {
  const { store, t } = useApp();
  const { title, subtitle } = useTexts(featureId, option);
  const [peers, setPeers] = useState<PeerEntry[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [chosen, setChosen] = useState(option.value);
  const [search, setSearch] = useState("");
  const load = () => {
    setError(null);
    store.loadPeers().then(setPeers, (e: unknown) => setError(describe(e)));
  };
  useEffect(load, [store]);
  const toggle = (id: string, on: boolean) => setChosen((all) => (on ? [...all, id] : all.filter((x) => x !== id)));
  // In the order they had when the dialog opened, so that no row moves under the finger.
  const rows = peerRows(peers ?? [], option.value, option.groups, search);
  const same = chosen.length === option.value.length && chosen.every((id) => option.value.includes(id));
  const tooMany = chosen.length > option.maxItems;
  return (
    <Dialog
      title={title} onClose={onClose}
      actions={[{ text: t("web_cancel") }, { text: t("web_confirm"), tone: "accent", disabled: same || tooMany, run: () => onChange(chosen) }]}
    >
      {subtitle && <p className="nk-hint">{subtitle}</p>}
      <TextField label={t("web_peers_search")} placeholder={t("web_peers_search")} icon="search" value={search} onChange={setSearch} clear={t("web_clear")} />
      <Group>
        {error !== null && <Row title={t("web_load_failed")} subtitle={`${t("web_peers_failed")} ${error}`} onClick={load} />}
        {peers === null && error === null && <Row title={t("web_peers_loading")} />}
        {rows.slice(0, SHOWN).map((p) => (
          <CheckRow
            key={p.id} title={p.name} subtitle={!p.known ? t("web_peers_unknown") : p.group && t("web_peers_group")}
            on={chosen.includes(p.id)} onChange={(on) => toggle(p.id, on)}
          />
        ))}
      </Group>
      <p className={`nk-hint ${tooMany ? "wrong" : ""}`}>{rows.length > SHOWN ? t("web_peers_more", rows.length - SHOWN) : t("web_peers_limit", option.maxItems)}</p>
    </Dialog>
  );
}
