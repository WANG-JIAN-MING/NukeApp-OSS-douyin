import type { Language } from "../bridge/protocol";
import { useApp } from "../context";
import { Badge, Empty, Group, Page, SelectRow, SwitchRow } from "../nukeui";

export function Settings({ back }: { back(): void }) {
  const { state, store, t } = useApp();
  const s = state.settings;
  const languages: { value: Language; text: string }[] = [
    { value: "system", text: t("web_language_system") },
    { value: "zh-Hans", text: t("web_language_hans") },
    { value: "zh-Hant", text: t("web_language_hant") },
    { value: "en", text: t("web_language_en") },
  ];
  return (
    <Page title={t("web_tab_settings")} back={back} backLabel={t("web_back")}>
      {!s ? <Empty title={t("web_load_failed")} /> : (
        <>
          <Group title={t("web_appearance")} lines={64}>
            <SelectRow title={t("web_language")} icon={<Badge icon="language" />} value={s.language} options={languages} onChange={(v) => void store.setLanguage(v)} />
            <SwitchRow
              title={t("web_haptics")} subtitle={t("web_haptics_desc")} icon={<Badge icon="vibrate" />} on={s.haptics}
              // The first vibration tells that it works.
              onChange={(haptics) => void store.setSettings({ haptics }).then(() => store.vibrate(true))}
            />
          </Group>
          <Group title={t("web_section_developer")}>
            <SwitchRow
              title={t("web_developer_mode")} subtitle={t("web_developer_mode_desc")} icon={<Badge icon="dev" />}
              on={s.developerMode} onChange={(developerMode) => void store.setSettings({ developerMode })}
            />
          </Group>
        </>
      )}
    </Page>
  );
}
