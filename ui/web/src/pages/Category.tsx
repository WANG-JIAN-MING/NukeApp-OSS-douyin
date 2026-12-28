import { FeatureGroup } from "../components/Features";
import { useApp } from "../context";
import { Page } from "../nukeui";

export function Category({ id, back }: { id: string; back(): void }) {
  const { state, t } = useApp();
  const title = t.find(`category_${id}`) ?? id;
  return (
    <Page title={title} back={back} backLabel={t("web_back")}>
      <FeatureGroup title={title} features={state.features?.filter((f) => f.category === id) ?? []} />
    </Page>
  );
}
