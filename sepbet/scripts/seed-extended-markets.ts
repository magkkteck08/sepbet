import dotenv from "dotenv";
dotenv.config({ path: ".env.local" });
dotenv.config();

import { createAdminClient } from "../src/lib/supabase/admin";
import { ensureExtendedMarketsForFixtures } from "../src/modules/simulator/engine";

async function seedNewMarkets() {
  const supabase = createAdminClient();
  const { data } = await supabase
    .from("fixtures")
    .select("id")
    .in("status", ["live", "scheduled"])
    .order("kickoff_at", { ascending: true })
    .limit(120);

  const ids = (data || []).map((f) => f.id);
  console.log(`Provisioning O/U 0.5, O/U 1.5, 1UP, Home/Away Ov & Corners for ${ids.length} fixtures...`);
  await ensureExtendedMarketsForFixtures(ids);
  console.log("✓ Extended markets ready.");
}

seedNewMarkets().catch((err) => {
  console.error(err);
  process.exit(1);
});