import dotenv from "dotenv";
dotenv.config({ path: ".env.local" });
dotenv.config();

import { createAdminClient } from "../src/lib/supabase/admin";

const REAL_SECONDS_PER_MATCH_MINUTE = 24;

async function checkLiveSync() {
  const supabase = createAdminClient();
  const nowMs = Date.now();

  const { data: fixtures, error } = await supabase
    .from("fixtures")
    .select(
      `
      id, status, kickoff_at, live_minute, live_home_score, live_away_score, updated_at,
      competition:competitions (name),
      home_team:teams!fixtures_home_team_id_fkey (name),
      away_team:teams!fixtures_away_team_id_fkey (name)
    `
    )
    .in("status", ["live", "scheduled"])
    .order("status", { ascending: true })
    .order("kickoff_at", { ascending: true })
    .limit(20);

  if (error) throw new Error(error.message);

  const rows = (fixtures || []).map((f) => {
    const comp = Array.isArray(f.competition) ? f.competition[0] : f.competition;
    const home = Array.isArray(f.home_team) ? f.home_team[0] : f.home_team;
    const away = Array.isArray(f.away_team) ? f.away_team[0] : f.away_team;
    const kickoffMs = new Date(f.kickoff_at).getTime();
    const expectedMin =
      f.status === "live"
        ? Math.min(90, Math.max(1, Math.floor((nowMs - kickoffMs) / 1000 / REAL_SECONDS_PER_MATCH_MINUTE) + 1))
        : 0;

    return {
      League: comp?.name || "-",
      Match: `${home?.name || "?"} vs ${away?.name || "?"}`,
      Status: f.status.toUpperCase(),
      Kickoff: new Date(f.kickoff_at).toLocaleTimeString(),
      Score: f.status === "live" ? `${f.live_home_score} - ${f.live_away_score}` : "-",
      DB_Min: f.status === "live" ? `${f.live_minute}'` : "-",
      Expected_Min: f.status === "live" ? `${expectedMin}'` : "-",
    };
  });

  console.table(rows);
}

checkLiveSync().catch((err) => {
  console.error(err);
  process.exit(1);
});