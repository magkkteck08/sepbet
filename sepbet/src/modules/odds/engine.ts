import { createAdminClient } from "@/lib/supabase/admin";
import { PLATFORM_CONFIG } from "@/lib/config";
import { calculateMatchMarkets, type TeamStrength } from "@/modules/odds/math";

export async function generateOddsForUpcomingFixtures(options?: {
  limit?: number;
  margin?: number;
  reason?: string;
}) {
  const supabase = createAdminClient();
  const limit = options?.limit ?? 120;
  const margin = options?.margin ?? PLATFORM_CONFIG.defaultBookmakerMargin;
  const reason = options?.reason ?? "engine_recalc";

  const { data: fixtures, error: fixErr } = await supabase
    .from("fixtures")
    .select("id, home_team_id, away_team_id, kickoff_at")
    .eq("status", "scheduled")
    .gte("kickoff_at", new Date().toISOString())
    .order("kickoff_at", { ascending: true })
    .limit(limit);

  if (fixErr) throw new Error(`Failed to fetch fixtures: ${fixErr.message}`);
  if (!fixtures || fixtures.length === 0) {
    return { fixturesPriced: 0, oddsUpdated: 0, skippedManualOverrides: 0 };
  }

  const fixtureIds = fixtures.map((f) => f.id);
  const teamIds = Array.from(
    new Set(fixtures.flatMap((f) => [f.home_team_id, f.away_team_id]))
  );

  // 1. Load team ratings in 1 query
  const { data: ratingRows } = await supabase
    .from("team_ratings")
    .select("team_id, elo_rating, attack_strength, defense_strength, home_advantage")
    .in("team_id", teamIds);

  const ratingMap = new Map<string, TeamStrength>();
  for (const r of ratingRows || []) {
    ratingMap.set(r.team_id, {
      elo_rating: Number(r.elo_rating),
      attack_strength: Number(r.attack_strength),
      defense_strength: Number(r.defense_strength),
      home_advantage: Number(r.home_advantage),
    });
  }

  // 2. Load existing markets for all fixtures in 1 query
  const { data: existingMarkets } = await supabase
    .from("markets")
    .select("id, fixture_id, market_type, line")
    .in("fixture_id", fixtureIds);

  const marketIdByKey = new Map<string, string>();
  for (const m of existingMarkets || []) {
    marketIdByKey.set(`${m.fixture_id}:${m.market_type}:${m.line ?? ""}`, m.id);
  }

  // Compute all markets in memory
  const calculatedByFixture = fixtures.map((f) => ({
    fixture: f,
    calc: calculateMatchMarkets(
      ratingMap.get(f.home_team_id),
      ratingMap.get(f.away_team_id),
      margin
    ),
  }));

  // 3. Batch-insert missing markets
  const marketsToInsert: {
    fixture_id: string;
    market_type: string;
    line: number | null;
    status: string;
  }[] = [];

  for (const item of calculatedByFixture) {
    for (const m of item.calc.markets) {
      const key = `${item.fixture.id}:${m.marketType}:${m.line ?? ""}`;
      if (!marketIdByKey.has(key)) {
        marketsToInsert.push({
          fixture_id: item.fixture.id,
          market_type: m.marketType,
          line: m.line,
          status: "open",
        });
      }
    }
  }

  for (let i = 0; i < marketsToInsert.length; i += 200) {
    const { data: inserted, error } = await supabase
      .from("markets")
      .insert(marketsToInsert.slice(i, i + 200))
      .select("id, fixture_id, market_type, line");
    if (error) throw new Error(`Markets insert failed: ${error.message}`);
    for (const m of inserted || []) {
      marketIdByKey.set(`${m.fixture_id}:${m.market_type}:${m.line ?? ""}`, m.id);
    }
  }

  // 4. Batch-upsert all selections
  const selectionsToUpsert: { market_id: string; code: string; label: string }[] = [];
  const expectedBySelKey = new Map<
    string,
    { decimalOdds: number; probability: number }
  >();

  for (const item of calculatedByFixture) {
    for (const m of item.calc.markets) {
      const marketId = marketIdByKey.get(
        `${item.fixture.id}:${m.marketType}:${m.line ?? ""}`
      );
      if (!marketId) continue;
      for (const s of m.selections) {
        selectionsToUpsert.push({ market_id: marketId, code: s.code, label: s.label });
        expectedBySelKey.set(`${marketId}:${s.code}`, {
          decimalOdds: s.decimalOdds,
          probability: s.probability,
        });
      }
    }
  }

  const selectionIdByKey = new Map<string, string>();
  for (let i = 0; i < selectionsToUpsert.length; i += 300) {
    const { data: upserted, error } = await supabase
      .from("selections")
      .upsert(selectionsToUpsert.slice(i, i + 300), { onConflict: "market_id,code" })
      .select("id, market_id, code");
    if (error) throw new Error(`Selections upsert failed: ${error.message}`);
    for (const s of upserted || []) {
      selectionIdByKey.set(`${s.market_id}:${s.code}`, s.id);
    }
  }

  // 5. Load existing odds in chunks
  const allSelIds = Array.from(selectionIdByKey.values());
  const existingOddsMap = new Map<
    string,
    { decimal_odds: number; is_manual_override: boolean }
  >();

  for (let i = 0; i < allSelIds.length; i += 300) {
    const { data: rows } = await supabase
      .from("odds")
      .select("selection_id, decimal_odds, is_manual_override")
      .in("selection_id", allSelIds.slice(i, i + 300));
    for (const o of rows || []) {
      existingOddsMap.set(o.selection_id, {
        decimal_odds: Number(o.decimal_odds),
        is_manual_override: o.is_manual_override,
      });
    }
  }

  // 6. Prepare batched odds + history payloads
  const oddsToUpsert: {
    selection_id: string;
    decimal_odds: number;
    implied_probability: number;
    margin_applied: number;
    is_manual_override: boolean;
    updated_at: string;
  }[] = [];

  const historyToInsert: {
    selection_id: string;
    previous_odds: number | null;
    new_odds: number;
    reason: string;
  }[] = [];

  let skippedManualOverrides = 0;
  const nowIso = new Date().toISOString();

  for (const [selKey, selId] of selectionIdByKey.entries()) {
    const expected = expectedBySelKey.get(selKey);
    if (!expected) continue;

    const current = existingOddsMap.get(selId);
    if (current?.is_manual_override) {
      skippedManualOverrides++;
      continue;
    }

    oddsToUpsert.push({
      selection_id: selId,
      decimal_odds: expected.decimalOdds,
      implied_probability: Number(expected.probability.toFixed(5)),
      margin_applied: margin,
      is_manual_override: false,
      updated_at: nowIso,
    });

    const changed =
      !current || Math.abs(current.decimal_odds - expected.decimalOdds) >= 0.01;
    if (changed) {
      historyToInsert.push({
        selection_id: selId,
        previous_odds: current?.decimal_odds ?? null,
        new_odds: expected.decimalOdds,
        reason,
      });
    }
  }

  for (let i = 0; i < oddsToUpsert.length; i += 300) {
    const { error } = await supabase
      .from("odds")
      .upsert(oddsToUpsert.slice(i, i + 300), { onConflict: "selection_id" });
    if (error) throw new Error(`Odds upsert failed: ${error.message}`);
  }

  for (let i = 0; i < historyToInsert.length; i += 300) {
    await supabase.from("odds_history").insert(historyToInsert.slice(i, i + 300));
  }

  return {
    fixturesPriced: fixtures.length,
    oddsUpdated: historyToInsert.length,
    skippedManualOverrides,
    margin,
  };
}
