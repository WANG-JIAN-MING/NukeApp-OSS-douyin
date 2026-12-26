import { useState } from "react";
import { useApp } from "../context";
import type { StringKey } from "../i18n/keys.gen";
import { Badge, Code, Dialog, Group, NavRow, type Open, Page, Pages, Row, StatusCard, Version } from "../nukeui";
import { Licenses } from "./Licenses";

const GUIDES: Record<"xposed" | "zygisk", { title: StringKey; steps: StringKey[] }> = {
  xposed: { title: "web_guide_xposed", steps: ["web_guide_enable", "web_guide_scope", "web_guide_restart"] },
  zygisk: { title: "web_guide_zygisk", steps: ["web_guide_zygisk_export", "web_guide_zygisk_install", "web_guide_zygisk_enable"] },
};

/** The module's own app: nothing here can be configured, because the settings live in the host's data. */
export const Standalone = () => <Pages home={(open) => <Guide open={open} />}>{(_, close) => <Licenses back={close} />}</Pages>;

function Guide({ open }: { open: Open }) {
  const { state, store, t } = useApp();
  const [shown, show] = useState<"xposed" | "zygisk" | null>(null);
  const close = () => show(null);
  return (
    <Page title={t("app_name")}>
      <StatusCard title={t("web_open_in_host")} subtitle={t("web_guide_open")} icon="open" tone="accent" onClick={() => void store.openHost()} />
      <Group title={t("web_guide")} lines={64}>
        <NavRow title={t("web_guide_xposed")} icon={<Badge icon="module" />} onClick={() => show("xposed")} />
        <NavRow title={t("web_guide_zygisk")} icon={<Badge icon="power" />} onClick={() => show("zygisk")} />
        <NavRow title={t("web_export")} subtitle={t("web_export_desc")} icon={<Badge icon="package" />} onClick={() => void store.exportApk()} />
      </Group>
      <Group title={t("web_about")} lines={64}>
        <Row title={t("web_info_build")} icon={<Badge icon="info" />} more={<Code>{state.info.buildId}</Code>} />
        <NavRow title={t("web_licenses")} icon={<Badge icon="license" />} onClick={() => open("licenses")} />
      </Group>
      <Version>{t("web_version_text", state.info.version)}</Version>
      {shown && (
        <Dialog title={t(GUIDES[shown].title)} onClose={close} actions={[{ text: t("web_close"), tone: "accent" }]}>
          <ol className="steps">{GUIDES[shown].steps.map((step) => <li key={step}>{t(step)}</li>)}</ol>
        </Dialog>
      )}
    </Page>
  );
}
