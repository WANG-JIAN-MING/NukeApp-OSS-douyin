import { useEffect, useState } from "react";
import type { FeatureOption, Food } from "../bridge/protocol";
import { useApp } from "../context";
import { CheckRow, Dialog, Group, Row } from "../nukeui";
import { describe } from "../state";
import { type EditorProps, useTexts } from "./Options";

type State = { kind: "loading" | "no_friends" | "no_pet" } | { kind: "failed"; error: string } | { kind: "ready"; foods: Food[] };

/** Chooses one of the foods that the pets of the chosen friends take. Empty stands for any free food. */
export function FoodEditor({ featureId, option, options, onChange, onClose }: EditorProps<Extract<FeatureOption, { kind: "string" }>>) {
  const { store, t } = useApp();
  const { title, subtitle } = useTexts(featureId, option);
  const [chosen, setChosen] = useState(option.value);
  const [state, setState] = useState<State>({ kind: "loading" });
  const [friends] = useState(() => options.flatMap((o) => (o.kind === "peer_list" ? o.value : [])));
  const load = () => {
    if (friends.length === 0) return setState({ kind: "no_friends" });
    setState({ kind: "loading" });
    store.loadFoods(friends).then(
      (foods) => setState(foods ? { kind: "ready", foods } : { kind: "no_pet" }),
      (e: unknown) => setState({ kind: "failed", error: describe(e) }),
    );
  };
  useEffect(load, [store, friends]);
  const foods = state.kind === "ready" ? state.foods : [];
  return (
    <Dialog
      title={title} onClose={onClose}
      actions={[{ text: t("web_cancel") }, { text: t("web_confirm"), tone: "accent", disabled: chosen === option.value, run: () => onChange(chosen) }]}
    >
      {subtitle && <p className="nk-hint">{subtitle}</p>}
      <Group>
        <CheckRow title={t("web_food_free")} on={chosen === ""} onChange={() => setChosen("")} />
        {option.value !== "" && !foods.some((f) => f.id === option.value) && (
          <CheckRow title={t("web_food_saved", option.value)} on={chosen === option.value} onChange={() => setChosen(option.value)} />
        )}
        {foods.map((f) => (
          <CheckRow key={f.id} title={f.name} subtitle={f.price > 0 ? t("web_food_price", f.price) : t("web_food_price_free")} on={chosen === f.id} onChange={() => setChosen(f.id)} />
        ))}
        {state.kind === "failed" ? <Row title={t("web_load_failed")} subtitle={state.error} onClick={load} />
          : state.kind !== "ready" && <Row title={t(`web_food_${state.kind}`)} />}
      </Group>
    </Dialog>
  );
}
