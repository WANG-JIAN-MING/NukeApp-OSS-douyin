import { type ReactNode, useMemo, useState } from "react";
import type { ImAnswer } from "../bridge/protocol";
import { MAX_BODY, parseBase64, parseHex, parseMessage, toBase64, toHex } from "../bytes";
import { copy } from "../components/copy";
import { useApp } from "../context";
import type { StringKey } from "../i18n/keys.gen";
import { Button, Code, Dialog, Group, Mark, Page, Row, Segments, TextArea, TextField } from "../nukeui";
import { describe } from "../state";

type Format = "json" | "hex" | "base64";
const FORMATS: { value: Format; text: string }[] = [{ value: "json", text: "JSON" }, { value: "hex", text: "Hex" }, { value: "base64", text: "Base64" }];
const WRONG: Record<Format, StringKey> = { json: "web_requests_wrong_json", hex: "web_requests_wrong_hex", base64: "web_requests_wrong_base64" };
const MAX_INT = 0x7fffffff;
const MAX_TAG = 0x1fffffff;
/** How much of a long text is shown; copying takes all of it. */
const SHOWN = 4096;

/** A whole number from `min` to `max`, or null. */
const whole = (text: string, min: number, max: number) => {
  const n = /^\d{1,10}$/.test(text.trim()) ? Number(text) : NaN;
  return n >= min && n <= max ? n : null;
};

interface Ready { cmd: number; inboxType: number; bodyTag?: number; bytes: Uint8Array }

/** For developers: any request to Douyin's message servers, and what they answer. */
export function Requests({ back }: { back(): void }) {
  const { state, store, t } = useApp();
  const [cmd, setCmd] = useState("");
  const [inbox, setInbox] = useState("1");
  const [tag, setTag] = useState("");
  const [format, setFormat] = useState<Format>("json");
  const [text, setText] = useState("");
  const [problem, setProblem] = useState<string | null>(null);
  const [ready, setReady] = useState<Ready | null>(null);
  const [answer, setAnswer] = useState<ImAnswer | string | null>(null);

  // An empty body is a valid message.
  const body = useMemo(() => (format === "json" ? parseMessage(text.trim() || "{}") : format === "hex" ? parseHex(text) : parseBase64(text)), [format, text]);
  const command = whole(cmd, 1, MAX_INT);
  const inboxType = whole(inbox, 0, MAX_INT);
  const bodyTag = tag.trim() ? whole(tag, 1, MAX_TAG) : undefined;
  const complete = command !== null && inboxType !== null && bodyTag !== null && body !== null;
  const edit = (set: (text: string) => void) => (value: string) => { setProblem(null); set(value); };

  const prepare = async () => {
    if (!complete) return;
    try {
      const bytes = body instanceof Uint8Array ? body : parseBase64(await store.encode(body))!;
      if (bytes.length > MAX_BODY) setProblem(t("web_requests_too_large"));
      else setReady({ cmd: command, inboxType, bodyTag, bytes });
    } catch (e) {
      setProblem(describe(e));
    }
  };
  const send = ({ bytes, ...request }: Ready) => {
    setAnswer(null);
    void store.sendRequest({ ...request, body: toBase64(bytes) }).then((a) => a !== null && setAnswer(a));
  };
  const note = body === null ? t(WRONG[format]) : problem ?? (body instanceof Uint8Array ? t("web_requests_size", body.length) : t("web_requests_json_hint"));
  return (
    <Page title={t("web_requests")} back={back} backLabel={t("web_back")}>
      <Group>
        <div className="form">
          <p className="nk-hint">{t("web_requests_hint")}</p>
          <Field title={t("web_requests_cmd")}><TextField label={t("web_requests_cmd")} value={cmd} onChange={edit(setCmd)} inputMode="numeric" maxLength={10} wrong={cmd !== "" && command === null} /></Field>
          <Field title={t("web_requests_inbox")}><TextField label={t("web_requests_inbox")} value={inbox} onChange={edit(setInbox)} inputMode="numeric" maxLength={10} wrong={inboxType === null} /></Field>
          <Field title={t("web_requests_tag")} hint={t("web_requests_tag_hint")}><TextField label={t("web_requests_tag")} value={tag} onChange={edit(setTag)} inputMode="numeric" maxLength={9} wrong={bodyTag === null} /></Field>
          <Field title={t("web_requests_body")} hint={note} wrong={body === null || problem !== null}>
            <Segments label={t("web_requests_body")} value={format} options={FORMATS} onChange={(f) => { setProblem(null); setFormat(f); }} />
            <TextArea label={t("web_requests_body")} value={text} rows={7} wrong={body === null || problem !== null} onChange={edit(setText)} />
          </Field>
          <Button tone="accent" disabled={!complete || state.sending} onClick={() => void prepare()}>{t(state.sending ? "web_requests_sending" : "web_requests_send")}</Button>
        </div>
      </Group>
      {typeof answer === "string" && <Group title={t("web_requests_answer")}><Row title={t("web_requests_failed")} icon={<Mark tone="danger" />} more={<Code>{answer}</Code>} /></Group>}
      {answer !== null && typeof answer === "object" && <Answer key={answer.body} answer={answer} />}
      {ready && (
        <Dialog
          title={t("web_requests_confirm_title", ready.cmd)} onClose={() => setReady(null)}
          actions={[{ text: t("web_cancel") }, { text: t("web_requests_send"), tone: "accent", run: () => send(ready) }]}
        >
          <p className="nk-say">{t("web_requests_confirm", ready.bytes.length)}</p>
          <pre className="nk-code">{toHex(ready.bytes.subarray(0, 256))}{ready.bytes.length > 256 && "…"}</pre>
        </Dialog>
      )}
    </Page>
  );
}

const Field = ({ title, hint, wrong, children }: { title: string; hint?: string; wrong?: boolean; children: ReactNode }) => (
  <div className="nk-part"><h3>{title}</h3>{children}{hint && <p className={`nk-hint ${wrong ? "wrong" : ""}`}>{hint}</p>}</div>
);

function Answer({ answer }: { answer: ImAnswer }) {
  const { store, t } = useApp();
  const [format, setFormat] = useState<Format>("hex");
  const [json, setJson] = useState<string | null>(null);
  const bytes = useMemo(() => parseBase64(answer.body)!, [answer.body]);
  const show = async (f: Format) => {
    if (f === "json" && json === null) {
      const message = await store.decode(answer.body);
      if (message === null) return store.notify("web_requests_no_message");
      setJson(JSON.stringify(message, null, 2));
    }
    setFormat(f);
  };
  const text = format === "json" ? json! : format === "hex" ? toHex(bytes) : answer.body;
  return (
    <Group title={t("web_requests_answer")} lines={64}>
      <Row
        title={answer.status === null ? t("web_requests_no_status") : t("web_requests_status", answer.status)} subtitle={t("web_requests_size", bytes.length)}
        icon={<Mark tone={answer.status === 0 ? "success" : "warning"} />} more={answer.error && <Code>{answer.error}</Code>}
      />
      <div className="form">
        <Segments label={t("web_requests_answer")} value={format} options={FORMATS} onChange={(f) => void show(f)} />
        <pre className="nk-code">{text.slice(0, SHOWN)}{text.length > SHOWN && "…"}</pre>
        <Button onClick={() => store.notify(copy(text) ? "web_copied" : "web_copy_failed")}>{t("web_copy")}</Button>
      </div>
    </Group>
  );
}
