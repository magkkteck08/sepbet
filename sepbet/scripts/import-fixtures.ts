import dotenv from "dotenv";
dotenv.config({ path: ".env.local" });
dotenv.config();

import { createAdminClient } from "../src/lib/supabase/admin";
import {
  fetchOpenFootballJson,
  importOpenFootballDataset,
} from "../src/modules/fixtures/importer";

async function run() {
  const supabase = createAdminClient();
  const targetSlug = process.argv[2]; // optional: pass a single competition slug

  let query = supabase
    .from("competitions")
    .select("name, slug, openfootball_code")
    .eq("is_active", true)
    .not("openfootball_code", "is", null)
    .order("tier", { ascending: true });

  if (targetSlug) {
    query = query.eq("slug", targetSlug);
  }

  const { data: competitions, error } = await query;
  if (error || !competitions) {
    throw new Error(error?.message || "Failed to load competitions");
  }

  console.log(`Starting OpenFootball sync for ${competitions.length} competition(s)...\n`);

  for (const comp of competitions) {
    if (!comp.openfootball_code) continue;

    const fetched = await fetchOpenFootballJson(comp.openfootball_code);
    if (!fetched) {
      console.log(`- ${comp.name} (${comp.openfootball_code}): no dataset found on OpenFootball, skipping.`);
      continue;
    }

    const summary = await importOpenFootballDataset({
      competitionSlug: comp.slug,
      dataset: fetched.dataset,
      seasonName: fetched.sourceSeason,
    });

    console.log(
      `✓ ${summary.competition} [${summary.season}] -> ${summary.insertedOrUpdated} fixtures synced, ${summary.resultsSynced} results, ${summary.skipped} skipped`
    );
  }

  console.log("\nOpenFootball fixture import complete.");
}

run().catch((err) => {
  console.error("Import failed:", err);
  process.exit(1);
});
