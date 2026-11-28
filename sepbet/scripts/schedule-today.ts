import dotenv from "dotenv";
dotenv.config({ path: ".env.local" });
dotenv.config();

import { createAdminClient } from "../src/lib/supabase/admin";
import { generateOddsForUpcomingFixtures } from "../src/modules/odds/engine";

async function scheduleToday() {
  const supabase = createAdminClient();
  const { data: comps } = await supabase
    .from("competitions")
    .select("id, name, slug")
    .eq("is_active", true)
    .order("tier", { ascending: true });

  const now = Date.now();
  let totalScheduled = 0;

  for (let cIdx = 0; cIdx < (comps || []).length; cIdx++) {
    const comp = comps![cIdx];

    const { data: upcoming } = await supabase
      .from("fixtures")
      .select("id")
      .eq("competition_id", comp.id)
      .eq("status", "scheduled")
      .order("kickoff_at", { ascending: true })
      .limit(10);

    if (!upcoming || upcoming.length === 0) continue;

    // Slight league offset (0-4 mins) + 7-min stagger between matches in the same league
    const leagueOffsetMin = cIdx % 5;

    for (let i = 0; i < upcoming.length; i++) {
      const isWave2 = i >= 5;
      const slotInWave = i % 5;
      const delayMinutes = isWave2
        ? 66 + leagueOffsetMin + slotInWave * 7 // Wave 2: ~30 mins after Wave 1 finishes
        : 1 + leagueOffsetMin + slotInWave * 7; // Wave 1: staggered starting in 1 min

      const kickoffIso = new Date(now + delayMinutes * 60 * 1000).toISOString();

      await supabase
        .from("fixtures")
        .update({ kickoff_at: kickoffIso, updated_at: new Date().toISOString() })
        .eq("id", upcoming[i].id);

      totalScheduled++;
    }
  }

  console.log(`✓ Staggered ${totalScheduled} fixtures across ${(comps || []).length} leagues.`);
  const priced = await generateOddsForUpcomingFixtures({ limit: 150, reason: "staggered_today_schedule" });
  console.log("✓ SmartOdds priced:", priced);
}

scheduleToday().catch((err) => {
  console.error(err);
  process.exit(1);
});