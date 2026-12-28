import { type PointerEvent, type ReactNode, useState } from "react";
import { Icon } from "./Icon";
import { colored, DEFAULT_ACCENT, fromHsv, type Hsv, normalizeHex, PRESETS, toHsv } from "./color";
import { TextField } from "./controls";
import { Dialog } from "./Dialog";
import { Slider } from "./Slider";

export interface ColorTexts { title: string; presets: string; recent: string; custom: string; palette: string; hue: string; wrong: string; cancel: string; save: string }

/** A square with a colour; "!" when there is none. */
export const Swatch = ({ color }: { color: string | null }) => <span className="nk-swatch" style={color ? colored(color) : undefined}>{color === null && "!"}</span>;

/** Presets, colours used before, a field for a number, and a square for saturation and value with a slider for the hue. */
export function ColorDialog({ value, recent, texts, onSave, onClose }: { value: string; recent: string[]; texts: ColorTexts; onSave(hex: string): void; onClose(): void }) {
  const [text, setText] = useState(value);
  // Kept beside the text: grey has no hue, and black no saturation.
  const [hsv, setHsv] = useState(() => toHsv(value));
  const hex = normalizeHex(text);
  const write = (next: string) => {
    setText(next);
    const color = normalizeHex(next);
    if (color) setHsv(toHsv(color));
  };
  const drag = (next: Hsv) => {
    setHsv(next);
    setText(fromHsv(next));
  };
  const history = recent.filter((c) => !PRESETS.includes(c));
  return (
    <Dialog
      title={texts.title} onClose={onClose}
      actions={[{ text: texts.cancel }, { text: texts.save, tone: "accent", disabled: hex === null || hex === value, run: () => hex !== null && onSave(hex) }]}
    >
      <Part title={texts.presets}><Swatches colors={PRESETS} chosen={hex} onChoose={write} /></Part>
      {history.length > 0 && <Part title={texts.recent}><Swatches colors={history} chosen={hex} onChoose={write} /></Part>}
      <Part title={texts.custom}>
        <div className="nk-color"><TextField label={texts.custom} value={text} placeholder={DEFAULT_ACCENT} maxLength={9} wrong={hex === null} onChange={write} /><Swatch color={hex} /></div>
        {hex === null && <p className="nk-hint wrong">{texts.wrong}</p>}
      </Part>
      <Part title={texts.palette}>
        <Square hsv={hsv} label={texts.palette} onChange={drag} />
        <Slider label={texts.hue} className="hue" min={0} max={359} value={Math.min(359, Math.round(hsv.h))} onChange={(h) => drag({ ...hsv, h })} />
      </Part>
    </Dialog>
  );
}

const Part = ({ title, children }: { title: string; children: ReactNode }) => <div className="nk-part"><h3>{title}</h3>{children}</div>;

const Swatches = ({ colors, chosen, onChoose }: { colors: string[]; chosen: string | null; onChoose(hex: string): void }) => (
  <div className="nk-swatches">
    {colors.map((c) => (
      <button key={c} type="button" className="nk-swatch" data-press aria-label={c} aria-pressed={c === chosen} style={colored(c)} onClick={() => onChoose(c)}>
        {c === chosen && <Icon name="check" size={18} />}
      </button>
    ))}
  </div>
);

/** From white to the hue on the way to the right, and to black on the way down. Who cannot drag can write the number. */
function Square({ hsv, label, onChange }: { hsv: Hsv; label: string; onChange(hsv: Hsv): void }) {
  const move = (e: PointerEvent<HTMLDivElement>) => {
    if (e.type === "pointerdown") e.currentTarget.setPointerCapture(e.pointerId);
    else if (!e.currentTarget.hasPointerCapture(e.pointerId)) return;
    const box = e.currentTarget.getBoundingClientRect();
    const part = (at: number, size: number) => Math.min(1, Math.max(0, at / size));
    onChange({ h: hsv.h, s: part(e.clientX - box.left, box.width), v: 1 - part(e.clientY - box.top, box.height) });
  };
  return (
    <div className="nk-square" role="img" aria-label={label} style={{ backgroundColor: fromHsv({ h: hsv.h, s: 1, v: 1 }) }} onPointerDown={move} onPointerMove={move}>
      <i style={{ left: `${hsv.s * 100}%`, top: `${(1 - hsv.v) * 100}%`, background: fromHsv(hsv) }} />
    </div>
  );
}
