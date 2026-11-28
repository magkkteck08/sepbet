import dotenv from "dotenv";
dotenv.config({ path: ".env.local" });
dotenv.config();

import { createAdminClient } from "../src/lib/supabase/admin";
import { generateOddsForUpcomingFixtures } from "../src/modules/odds/engine";
import { settlePendingBets } from "../src/modules/simulator/engine";

async function resyncAllMatches() {
  const supabase = createAdminClient();
  const nowMs = Date.now();
  const nowIso = new Date(nowMs).toISOString();

  // 1. Finish all currently stuck live matches cleanly
  const { data: stuckLive } = await supabase
    .from("fixtures")
    .select("id, live_home_score, live_away_score")
    .eq("status", "live");

  if (stuckLive && stuckLive.length > 0) {
    console.log(`Finishing ${stuckLive.length} stuck live matches...`);
    const stuckIds = stuckLive.map((f) => f.id);

    await supabase
      .from("fixtures")
      .update({ status: "finished", live_minute: 90, updated_at: nowIso })
      .in("id", stuckIds);

    await supabase.from("match_results").upsert(
      stuckLive.map((f) => ({
        fixture_id: f.id,
        home_score: f.live_home_score ?? 0,
        away_score: f.live_away_score ?? 0,
        recorded_at: nowIso,
      })),
      { onConflict: "fixture_id" }
    );

    await supabase
      .from("markets")
      .update({ status: "settled", updated_at: nowIso })
      .in("fixture_id", stuckIds);
  }

  // 2. Push any old past-due scheduled fixtures to +24h so they don't flood the engine
  const tomorrowIso = new Date(nowMs + 24 * 60 * 60 * 1000).toISOString();
  await supabase
    .from("fixtures")
    .update({ kickoff_at: tomorrowIso, updated_at: nowIso })
    .eq("status", "scheduled")
    .lte("kickoff_at", nowIso);

  // 3. Settle pending bets from the finished matches
  const settled = await settlePendingBets();
  console.log("✓ Settled pending bets:", settled);

  // 4. Schedule 2 matches per league for Wave 1 (starting in 1 min) and 2 for Wave 2 (+66 min)
  const { data: comps } = await supabase
    .from("competitions")
    .select("id, name")
    .eq("is_active", true)
    .order("tier", { ascending: true });

  let totalScheduled = 0;

  for (let cIdx = 0; cIdx < (comps || []).length; cIdx++) {
    const comp = comps![cIdx];
    const { data: upcoming } = await supabase
      .from("fixtures")
      .select("id")
      .eq("competition_id", comp.id)
      .eq("status", "scheduled")
      .order("kickoff_at", { ascending: true })
      .limit(4);

    if (!upcoming || upcoming.length === 0) continue;

    const leagueOffsetMin = cIdx % 4;
    for (let i = 0; i < upcoming.length; i++) {
      const isWave2 = i >= 2;
      const slot = i % 2;
      const delayMinutes = isWave2
        ? 66 + leagueOffsetMin + slot * 6
        : 1 + leagueOffsetMin + slot * 6;

      await supabase
        .from("fixtures")
        .update({
          kickoff_at: new Date(nowMs + delayMinutes * 60 * 1000).toISOString(),
          live_minute: 0,
          live_home_score: 0,
          live_away_score: 0,
          updated_at: nowIso,
        })
        .eq("id", upcoming[i].id);

      totalScheduled++;
    }
  }

  console.log(`✓ Scheduled ${totalScheduled} clean staggered fixtures across ${(comps || []).length} leagues.`);
  const priced = await generateOddsForUpcomingFixtures({ limit: 120, reason: "clean_resync" });
  console.log("✓ SmartOdds priced:", priced);
}

resyncAllMatches().catch((err) => {
  console.error(err);
  process.exit(1);
});