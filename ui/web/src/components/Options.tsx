import { useState } from "react";
import type { Feature, FeatureOption, Json } from "../bridge/protocol";
import { useApp } from "../context";
import { Dialog, Group, NavRow, SelectRow, SwitchRow, TextArea, TextField } from "../nukeui";

const same = (a: Json, b: Json) => JSON.stringify(a) === JSON.stringify(b);
const linesOf = (text: string) => text.split("\n").map((l) => l.trim()).filter(Boolean);

/** A feature's options. All changes are a draft until they are saved together. */
export function OptionsDialog({ feature, title, onClose }: { feature: Feature; title: string; onClose(): void }) {
  const { store, t } = useApp();
  const [saved] = useState(feature.options);
  const [draft, setDraft] = useState(saved);
  const [editing, setEditing] = useState<string | null>(null);
  const change = (key: string, value: Json) => setDraft((all) => all.map((o) => (o.key === key ? ({ ...o, value } as FeatureOption) : o)));
  const changed = draft.filter((o, i) => !same(o.value, saved[i]!.value));
  const edited = draft.find((o) => o.key === editing);
  return (
    <Dialog
      title={title} onClose={onClose} behind={edited !== undefined}
      actions={[
        { text: t("web_cancel") },
        { text: t("web_save"), tone: "accent", disabled: changed.length === 0, run: () => changed.forEach((o) => store.setOption(feature.id, o.key, o.value)) },
      ]}
    >
      <Group>
        {draft.map((o) => <OptionRow key={o.key} featureId={feature.id} option={o} onChange={(value) => change(o.key, value)} onOpen={() => setEditing(o.key)} />)}
      </Group>
      {edited && <Editor featureId={feature.id} option={edited} onChange={(value) => change(edited.key, value)} onClose={() => setEditing(null)} />}
    </Dialog>
  );
}

function useTexts(featureId: string, option: FeatureOption) {
  const { t } = useApp();
  const base = `option_${featureId.replace(/\./g, "_")}_${option.key}`;
  return { title: t.find(`${base}_title`) ?? option.key, subtitle: t.find(`${base}_desc`), choice: (v: string) => t.find(`${base}_${v.toLowerCase()}`) ?? v };
}

function OptionRow({ featureId, option, onChange, onOpen }: { featureId: string; option: FeatureOption; onChange(value: Json): void; onOpen(): void }) {
  const { t } = useApp();
  const { title, subtitle, choice } = useTexts(featureId, option);
  switch (option.kind) {
    case "bool": return <SwitchRow title={title} subtitle={subtitle} on={option.value} onChange={onChange} />;
    case "enum": return <SelectRow title={title} subtitle={subtitle} value={option.value} onChange={onChange} options={option.values.map((v) => ({ value: v, text: choice(v) }))} />;
    case "int": return <NavRow title={title} subtitle={subtitle} status={option.value} onClick={onOpen} />;
    case "string": return <NavRow title={title} subtitle={subtitle} status={option.value || t("web_option_empty")} onClick={onOpen} />;
    case "string_list": return <NavRow title={title} subtitle={subtitle} status={t("web_option_entries", option.value.length)} onClick={onOpen} />;
  }
}

/** Numbers, texts and lists have a dialog of their own, which stands in for the first one. */
function Editor({ featureId, option, onChange, onClose }: { featureId: string; option: FeatureOption; onChange(value: Json): void; onClose(): void }) {
  const { t } = useApp();
  const { title, subtitle } = useTexts(featureId, option);
  const [text, setText] = useState(Array.isArray(option.value) ? option.value.join("\n") : String(option.value));
  let value: Json = text;
  let hint: string | null = null;
  let wrong = false;
  if (option.kind === "int") {
    value = Number(text);
    wrong = !/^-?\d+$/.test(text) || value < option.min || value > option.max;
    hint = t("web_option_range", option.min, option.max);
  } else if (option.kind === "string_list") {
    value = linesOf(text);
    wrong = value.length > option.maxItems;
    hint = t("web_option_lines", option.maxItems);
  }
  return (
    <Dialog
      title={title} onClose={onClose}
      actions={[{ text: t("web_cancel") }, { text: t("web_confirm"), tone: "accent", disabled: wrong || same(value, option.value), run: () => onChange(value) }]}
    >
      {subtitle && <p className="nk-hint">{subtitle}</p>}
      {option.kind === "string_list" ? <TextArea label={title} value={text} onChange={setText} rows={6} wrong={wrong} /> : (
        <TextField
          label={title} value={text} onChange={setText} wrong={wrong} inputMode={option.kind === "int" ? "numeric" : "text"}
          maxLength={option.kind === "string" ? option.maxLength : undefined}
        />
      )}
      {hint && <p className={`nk-hint ${wrong ? "wrong" : ""}`}>{hint}</p>}
    </Dialog>
  );
}
