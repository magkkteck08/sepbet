import { createAdminClient } from "@/lib/supabase/admin";
import { PLATFORM_CONFIG } from "@/lib/config";
import { generateOddsForUpcomingFixtures } from "@/modules/odds/engine";
import type { TeamStrength } from "@/modules/odds/math";

const REAL_SECONDS_PER_MATCH_MINUTE = 24; // 90 match mins = 36 real mins
const NEXT_WAVE_DELAY_MINUTES = 30;
const MATCHES_PER_LEAGUE_WAVE = 2;
const MAX_CONCURRENT_LIVE = 35;
const FACTORIAL = [1, 1, 2, 6, 24, 120, 720, 5040, 40320];

function poissonPmf(k: number, lambda: number): number {
  return (Math.pow(lambda, k) * Math.exp(-lambda)) / FACTORIAL[k];
}

function clamp(val: number, min: number, max: number): number {
  return Math.max(min, Math.min(max, val));
}

function probToOdds(prob: number, margin: number): number {
  const safeProb = clamp(prob, 0.015, 0.98);
  return Number(clamp(1 / (safeProb * (1 + margin)), 1.02, 50.0).toFixed(2));
}

// Deterministic per-match tempo so some matches are tight (0-0/1-0) and others are goal-fests (3-2/4-1)
function getMatchTempo(fixtureId: string): number {
  let hash = 0;
  for (let i = 0; i < fixtureId.length; i++) {
    hash = (hash * 31 + fixtureId.charCodeAt(i)) % 1000;
  }
  if (hash < 200) return 0.78; // Cagey / defensive
  if (hash < 620) return 1.18; // Standard football
  if (hash < 860) return 1.52; // Open / attacking
  return 1.85; // End-to-end thriller
}

function computeLambdas(
  fixtureId: string,
  home?: Partial<TeamStrength>,
  away?: Partial<TeamStrength>
): { lambdaHome: number; lambdaAway: number; lambdaCorners: number } {
  const h = { elo_rating: 1500, attack_strength: 1, defense_strength: 1, home_advantage: 1.15, ...home };
  const a = { elo_rating: 1500, attack_strength: 1, defense_strength: 1, home_advantage: 1.15, ...away };

  const tempo = getMatchTempo(fixtureId);
  const baseGoals = 1.48 * tempo;
  const homeAdvFactor = Math.sqrt(clamp(h.home_advantage, 1.0, 1.4));
  let lambdaHome = baseGoals * h.attack_strength * a.defense_strength * homeAdvFactor;
  let lambdaAway = (baseGoals * a.attack_strength * h.defense_strength) / homeAdvFactor;

  const eloDiff = h.elo_rating + 65 - a.elo_rating;
  const eloFactor = Math.pow(10, clamp(eloDiff, -400, 400) / 1400);
  lambdaHome = clamp(lambdaHome * eloFactor, 0.35, 4.2);
  lambdaAway = clamp(lambdaAway / eloFactor, 0.35, 4.2);

  const lambdaCorners = clamp(9.5 * (0.85 + tempo * 0.18), 7.5, 13.5);
  return { lambdaHome, lambdaAway, lambdaCorners };
}

export function calculateAllMarketOdds(params: {
  currentHome: number;
  currentAway: number;
  currentCorners: number;
  homeLedBy1: boolean;
  awayLedBy1: boolean;
  minute: number;
  lambdaHome: number;
  lambdaAway: number;
  lambdaCorners: number;
  margin: number;
}): Record<string, Record<string, { prob: number; odds: number }>> {
  const {
    currentHome,
    currentAway,
    currentCorners,
    homeLedBy1,
    awayLedBy1,
    minute,
    lambdaHome,
    lambdaAway,
    lambdaCorners,
    margin,
  } = params;

  const remainingFraction = clamp((90 - minute) / 90, 0.02, 1);
  const remH = lambdaHome * remainingFraction;
  const remA = lambdaAway * remainingFraction;

  let homeWin = 0,
    draw = 0,
    awayWin = 0,
    over05 = 0,
    over15 = 0,
    over25 = 0,
    bttsYes = 0,
    homeOv05 = 0,
    homeOv15 = 0,
    awayOv05 = 0,
    awayOv15 = 0,
    total = 0;

  for (let dh = 0; dh <= 6; dh++) {
    const pH = poissonPmf(dh, remH);
    for (let da = 0; da <= 6; da++) {
      const p = pH * poissonPmf(da, remA);
      total += p;
      const fh = currentHome + dh;
      const fa = currentAway + da;
      const sum = fh + fa;

      if (fh > fa) homeWin += p;
      else if (fh === fa) draw += p;
      else awayWin += p;

      if (sum >= 1) over05 += p;
      if (sum >= 2) over15 += p;
      if (sum >= 3) over25 += p;
      if (fh >= 1 && fa >= 1) bttsYes += p;
      if (fh >= 1) homeOv05 += p;
      if (fh >= 2) homeOv15 += p;
      if (fa >= 1) awayOv05 += p;
      if (fa >= 2) awayOv15 += p;
    }
  }

  homeWin /= total;
  draw /= total;
  awayWin /= total;
  over05 /= total;
  over15 /= total;
  over25 /= total;
  bttsYes /= total;
  homeOv05 /= total;
  homeOv15 /= total;
  awayOv05 /= total;
  awayOv15 /= total;

  // 1UP probability: already won if team led by 1+, otherwise win prob + partial draw/lead-then-concede boost
  const oneUpHome = homeLedBy1 ? 0.98 : clamp(homeWin + draw * 0.42 + awayWin * 0.14, 0.05, 0.96);
  const oneUpAway = awayLedBy1 ? 0.98 : clamp(awayWin + draw * 0.42 + homeWin * 0.14, 0.05, 0.96);

  // Corners Over/Under 8.5
  const remCorners = lambdaCorners * remainingFraction;
  let under85Corners = 0;
  const needed = Math.max(0, 9 - currentCorners);
  if (needed > 0) {
    for (let c = 0; c < needed && c <= 8; c++) {
      under85Corners += poissonPmf(c, remCorners);
    }
  }
  const over85Corners = clamp(1 - under85Corners, 0.02, 0.98);

  return {
    match_result: {
      "1": { prob: homeWin, odds: probToOdds(homeWin, margin) },
      X: { prob: draw, odds: probToOdds(draw, margin) },
      "2": { prob: awayWin, odds: probToOdds(awayWin, margin) },
    },
    double_chance: {
      "1X": { prob: homeWin + draw, odds: probToOdds(homeWin + draw, margin) },
      "12": { prob: homeWin + awayWin, odds: probToOdds(homeWin + awayWin, margin) },
      X2: { prob: draw + awayWin, odds: probToOdds(draw + awayWin, margin) },
    },
    over_under_05: {
      "O0.5": { prob: over05, odds: probToOdds(over05, margin) },
      "U0.5": { prob: 1 - over05, odds: probToOdds(1 - over05, margin) },
    },
    over_under_15: {
      "O1.5": { prob: over15, odds: probToOdds(over15, margin) },
      "U1.5": { prob: 1 - over15, odds: probToOdds(1 - over15, margin) },
    },
    over_under: {
      "O2.5": { prob: over25, odds: probToOdds(over25, margin) },
      "U2.5": { prob: 1 - over25, odds: probToOdds(1 - over25, margin) },
    },
    btts: {
      YES: { prob: bttsYes, odds: probToOdds(bttsYes, margin) },
      NO: { prob: 1 - bttsYes, odds: probToOdds(1 - bttsYes, margin) },
    },
    one_up: {
      "1UP-H": { prob: oneUpHome, odds: probToOdds(oneUpHome, margin) },
      "1UP-A": { prob: oneUpAway, odds: probToOdds(oneUpAway, margin) },
    },
    team_totals: {
      "HO0.5": { prob: homeOv05, odds: probToOdds(homeOv05, margin) },
      "HO1.5": { prob: homeOv15, odds: probToOdds(homeOv15, margin) },
      "AO0.5": { prob: awayOv05, odds: probToOdds(awayOv05, margin) },
      "AO1.5": { prob: awayOv15, odds: probToOdds(awayOv15, margin) },
    },
    corners: {
      "CO8.5": { prob: over85Corners, odds: probToOdds(over85Corners, margin) },
      "CU8.5": { prob: 1 - over85Corners, odds: probToOdds(1 - over85Corners, margin) },
    },
  };
}

const EXTENDED_MARKET_DEFS: Array<{
  market_type: string;
  line: number | null;
  selections: Array<{ code: string; label: string }>;
}> = [
  {
    market_type: "over_under_05",
    line: 0.5,
    selections: [
      { code: "O0.5", label: "Over 0.5" },
      { code: "U0.5", label: "Under 0.5" },
    ],
  },
  {
    market_type: "over_under_15",
    line: 1.5,
    selections: [
      { code: "O1.5", label: "Over 1.5" },
      { code: "U1.5", label: "Under 1.5" },
    ],
  },
  {
    market_type: "one_up",
    line: 1,
    selections: [
      { code: "1UP-H", label: "Home 1UP" },
      { code: "1UP-A", label: "Away 1UP" },
    ],
  },
  {
    market_type: "team_totals",
    line: null,
    selections: [
      { code: "HO0.5", label: "Home Ov 0.5" },
      { code: "HO1.5", label: "Home Ov 1.5" },
      { code: "AO0.5", label: "Away Ov 0.5" },
      { code: "AO1.5", label: "Away Ov 1.5" },
    ],
  },
  {
    market_type: "corners",
    line: 8.5,
    selections: [
      { code: "CO8.5", label: "Ov 8.5 Corners" },
      { code: "CU8.5", label: "Un 8.5 Corners" },
    ],
  },
];

export async function ensureExtendedMarketsForFixtures(fixtureIds: string[]) {
  if (fixtureIds.length === 0) return;
  const supabase = createAdminClient();
  const nowIso = new Date().toISOString();
  const margin = PLATFORM_CONFIG.defaultBookmakerMargin;

  const { data: fixtures } = await supabase
    .from("fixtures")
    .select(
      "id, home_team_id, away_team_id, live_minute, live_home_score, live_away_score, live_home_corners, live_away_corners, home_led_by_1, away_led_by_1, markets(id, market_type)"
    )
    .in("id", fixtureIds);

  if (!fixtures || fixtures.length === 0) return;

  for (const fix of fixtures) {
    const existingTypes = new Set((fix.markets || []).map((m: { market_type: string }) => m.market_type));
    const missing = EXTENDED_MARKET_DEFS.filter((d) => !existingTypes.has(d.market_type));
    if (missing.length === 0) continue;

    const { lambdaHome, lambdaAway, lambdaCorners } = computeLambdas(fix.id);
    const prices = calculateAllMarketOdds({
      currentHome: fix.live_home_score || 0,
      currentAway: fix.live_away_score || 0,
      currentCorners: (fix.live_home_corners || 0) + (fix.live_away_corners || 0),
      homeLedBy1: Boolean(fix.home_led_by_1),
      awayLedBy1: Boolean(fix.away_led_by_1),
      minute: fix.live_minute || 0,
      lambdaHome,
      lambdaAway,
      lambdaCorners,
      margin,
    });

    for (const def of missing) {
      const { data: mkt } = await supabase
        .from("markets")
        .insert({
          fixture_id: fix.id,
          market_type: def.market_type,
          line: def.line,
          status: "open",
        })
        .select("id")
        .single();

      if (!mkt) continue;

      const { data: sels } = await supabase
        .from("selections")
        .insert(def.selections.map((s) => ({ market_id: mkt.id, code: s.code, label: s.label })))
        .select("id, code");

      if (sels && sels.length > 0) {
        const mktPrices = prices[def.market_type] || {};
        await supabase.from("odds").upsert(
          sels.map((s) => {
            const p = mktPrices[s.code] || { prob: 0.5, odds: 1.9 };
            return {
              selection_id: s.id,
              decimal_odds: p.odds,
              implied_probability: Number(p.prob.toFixed(5)),
              margin_applied: margin,
              updated_at: nowIso,
            };
          }),
          { onConflict: "selection_id" }
        );
      }
    }
  }
}

function evaluateLeg(
  marketType: string,
  code: string,
  res: {
    home_score: number;
    away_score: number;
    home_corners?: number;
    away_corners?: number;
    home_led_by_1?: boolean;
    away_led_by_1?: boolean;
  }
): boolean {
  const hg = res.home_score;
  const ag = res.away_score;
  const totalGoals = hg + ag;
  const totalCorners = (res.home_corners || 0) + (res.away_corners || 0);

  switch (marketType) {
    case "match_result":
      if (code === "1") return hg > ag;
      if (code === "X") return hg === ag;
      if (code === "2") return ag > hg;
      return false;
    case "double_chance":
      if (code === "1X") return hg >= ag;
      if (code === "X2") return ag >= hg;
      if (code === "12") return hg !== ag;
      return false;
    case "over_under_05":
      if (code === "O0.5") return totalGoals >= 1;
      if (code === "U0.5") return totalGoals === 0;
      return false;
    case "over_under_15":
      if (code === "O1.5") return totalGoals >= 2;
      if (code === "U1.5") return totalGoals <= 1;
      return false;
    case "over_under":
      if (code === "O2.5") return totalGoals >= 3;
      if (code === "U2.5") return totalGoals <= 2;
      return false;
    case "btts":
      if (code === "YES") return hg >= 1 && ag >= 1;
      if (code === "NO") return hg === 0 || ag === 0;
      return false;
    case "one_up":
      if (code === "1UP-H") return Boolean(res.home_led_by_1) || hg > ag;
      if (code === "1UP-A") return Boolean(res.away_led_by_1) || ag > hg;
      return false;
    case "team_totals":
      if (code === "HO0.5") return hg >= 1;
      if (code === "HO1.5") return hg >= 2;
      if (code === "AO0.5") return ag >= 1;
      if (code === "AO1.5") return ag >= 2;
      return false;
    case "corners":
      if (code === "CO8.5") return totalCorners >= 9;
      if (code === "CU8.5") return totalCorners <= 8;
      return false;
    default:
      return false;
  }
}

export async function settlePendingBets() {
  const supabase = createAdminClient();
  const { data: pendingBets } = await supabase
    .from("bets")
    .select("id, bet_slip_id")
    .eq("status", "pending")
    .limit(100);

  if (!pendingBets || pendingBets.length === 0) return { settledWon: 0, settledLost: 0 };

  let settledWon = 0;
  let settledLost = 0;

  for (const bet of pendingBets) {
    const { data: legs } = await supabase
      .from("bet_selections")
      .select(
        `
        fixture:fixtures (id, status, match_results (home_score, away_score, home_corners, away_corners, home_led_by_1, away_led_by_1)),
        market:markets (market_type),
        selection:selections (code)
      `
      )
      .eq("bet_slip_id", bet.bet_slip_id);

    if (!legs || legs.length === 0) continue;

    let anyLost = false;
    let allFinished = true;

    for (const leg of legs) {
      const fix = Array.isArray(leg.fixture) ? leg.fixture[0] : leg.fixture;
      const mkt = Array.isArray(leg.market) ? leg.market[0] : leg.market;
      const sel = Array.isArray(leg.selection) ? leg.selection[0] : leg.selection;

      if (!fix || fix.status !== "finished") {
        allFinished = false;
        continue;
      }

      const res = Array.isArray(fix.match_results) ? fix.match_results[0] : fix.match_results;
      if (!res) {
        allFinished = false;
        continue;
      }

      if (!evaluateLeg(mkt.market_type, sel.code, res)) {
        anyLost = true;
        break;
      }
    }

    if (anyLost) {
      await supabase
        .from("bets")
        .update({ status: "lost", settled_at: new Date().toISOString() })
        .eq("id", bet.id)
        .eq("status", "pending");
      settledLost++;
    } else if (allFinished) {
      const { error } = await supabase.rpc("settle_bet_payout_atomic", { p_bet_id: bet.id });
      if (!error) settledWon++;
    }
  }

  return { settledWon, settledLost };
}

async function scheduleNextWaveForCompetitions(competitionIds: string[]) {
  if (competitionIds.length === 0) return 0;
  const supabase = createAdminClient();
  const uniqueCompIds = Array.from(new Set(competitionIds));
  const nowMs = Date.now();
  let scheduledCount = 0;
  const newlyScheduledIds: string[] = [];

  for (const compId of uniqueCompIds) {
    const { count: stillLive } = await supabase
      .from("fixtures")
      .select("id", { count: "exact", head: true })
      .eq("competition_id", compId)
      .eq("status", "live");

    if ((stillLive ?? 0) > 0) continue;

    const { data: nextBatch } = await supabase
      .from("fixtures")
      .select("id")
      .eq("competition_id", compId)
      .eq("status", "scheduled")
      .order("kickoff_at", { ascending: true })
      .limit(MATCHES_PER_LEAGUE_WAVE);

    if (nextBatch && nextBatch.length > 0) {
      for (let i = 0; i < nextBatch.length; i++) {
        const kickoffIso = new Date(nowMs + (NEXT_WAVE_DELAY_MINUTES + i * 6) * 60 * 1000).toISOString();
        await supabase
          .from("fixtures")
          .update({ kickoff_at: kickoffIso, updated_at: new Date().toISOString() })
          .eq("id", nextBatch[i].id);
        newlyScheduledIds.push(nextBatch[i].id);
        scheduledCount++;
      }
    }
  }

  if (scheduledCount > 0) {
    await generateOddsForUpcomingFixtures({ limit: 80, reason: "next_wave_scheduled" });
    await ensureExtendedMarketsForFixtures(newlyScheduledIds);
  }

  return scheduledCount;
}

export async function processMatchLifecycleTick() {
  const supabase = createAdminClient();
  const nowMs = Date.now();
  const nowIso = new Date(nowMs).toISOString();
  const margin = PLATFORM_CONFIG.defaultBookmakerMargin;

  const { count: currentLiveCount } = await supabase
    .from("fixtures")
    .select("id", { count: "exact", head: true })
    .eq("status", "live");

  const slotsAvailable = Math.max(0, MAX_CONCURRENT_LIVE - (currentLiveCount ?? 0));

  let started = 0;
  if (slotsAvailable > 0) {
    const { data: dueFixtures } = await supabase
      .from("fixtures")
      .select("id")
      .eq("status", "scheduled")
      .lte("kickoff_at", nowIso)
      .order("kickoff_at", { ascending: true })
      .limit(slotsAvailable);

    if (dueFixtures && dueFixtures.length > 0) {
      const dueIds = dueFixtures.map((f) => f.id);
      await supabase
        .from("fixtures")
        .update({
          status: "live",
          kickoff_at: nowIso,
          live_minute: 1,
          live_home_score: 0,
          live_away_score: 0,
          live_home_corners: 0,
          live_away_corners: 0,
          home_led_by_1: false,
          away_led_by_1: false,
          updated_at: nowIso,
        })
        .in("id", dueIds);
      await ensureExtendedMarketsForFixtures(dueIds);
      started = dueIds.length;
    }
  }

  const { data: liveFixtures } = await supabase
    .from("fixtures")
    .select(
      "id, competition_id, kickoff_at, home_team_id, away_team_id, live_minute, live_home_score, live_away_score, live_home_corners, live_away_corners, home_led_by_1, away_led_by_1"
    )
    .eq("status", "live")
    .order("kickoff_at", { ascending: true })
    .limit(MAX_CONCURRENT_LIVE);

  if (!liveFixtures || liveFixtures.length === 0) {
    const settlement = await settlePendingBets();
    return { started, liveCount: 0, finished: 0, nextWaveScheduled: 0, ...settlement };
  }

  const teamIds = Array.from(new Set(liveFixtures.flatMap((f) => [f.home_team_id, f.away_team_id])));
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

  let finished = 0;
  const finishedCompIds: string[] = [];

  const CHUNK_SIZE = 10;
  for (let i = 0; i < liveFixtures.length; i += CHUNK_SIZE) {
    const chunk = liveFixtures.slice(i, i + CHUNK_SIZE);

    await Promise.all(
      chunk.map(async (fix) => {
        let kickoffMs = new Date(fix.kickoff_at).getTime();
        if (kickoffMs > nowMs) {
          kickoffMs = nowMs - REAL_SECONDS_PER_MATCH_MINUTE * 1000;
          await supabase
            .from("fixtures")
            .update({ kickoff_at: new Date(kickoffMs).toISOString() })
            .eq("id", fix.id);
        }

        const elapsedSec = Math.max(0, (nowMs - kickoffMs) / 1000);
        const targetMinute = clamp(Math.floor(elapsedSec / REAL_SECONDS_PER_MATCH_MINUTE) + 1, 1, 90);
        const prevMinute = fix.live_minute || 1;
        const deltaMinutes = Math.max(0, targetMinute - prevMinute);

        if (deltaMinutes === 0 && targetMinute < 90) return;

        const { lambdaHome, lambdaAway, lambdaCorners } = computeLambdas(
          fix.id,
          ratingMap.get(fix.home_team_id),
          ratingMap.get(fix.away_team_id)
        );

        let homeGoalsAdded = 0;
        let awayGoalsAdded = 0;
        let homeCornersAdded = 0;
        let awayCornersAdded = 0;

        for (let m = 0; m < deltaMinutes; m++) {
          const curMin = prevMinute + m + 1;
          // Slight late-game intensity boost (75'-90')
          const intensity = curMin >= 75 ? 1.25 : 1.0;

          if (Math.random() < (lambdaHome * intensity) / 90) homeGoalsAdded++;
          if (Math.random() < (lambdaAway * intensity) / 90) awayGoalsAdded++;

          if (Math.random() < (lambdaCorners * 0.54) / 90) homeCornersAdded++;
          if (Math.random() < (lambdaCorners * 0.46) / 90) awayCornersAdded++;
        }

        const newHomeScore = (fix.live_home_score || 0) + homeGoalsAdded;
        const newAwayScore = (fix.live_away_score || 0) + awayGoalsAdded;
        const newHomeCorners = (fix.live_home_corners || 0) + homeCornersAdded;
        const newAwayCorners = (fix.live_away_corners || 0) + awayCornersAdded;
        const newHomeLed = Boolean(fix.home_led_by_1) || newHomeScore > newAwayScore;
        const newAwayLed = Boolean(fix.away_led_by_1) || newAwayScore > newHomeScore;

        if (targetMinute >= 90) {
          await Promise.all([
            supabase
              .from("fixtures")
              .update({
                status: "finished",
                live_minute: 90,
                live_home_score: newHomeScore,
                live_away_score: newAwayScore,
                live_home_corners: newHomeCorners,
                live_away_corners: newAwayCorners,
                home_led_by_1: newHomeLed,
                away_led_by_1: newAwayLed,
                updated_at: nowIso,
              })
              .eq("id", fix.id),
            supabase.from("match_results").upsert(
              {
                fixture_id: fix.id,
                home_score: newHomeScore,
                away_score: newAwayScore,
                home_corners: newHomeCorners,
                away_corners: newAwayCorners,
                home_led_by_1: newHomeLed,
                away_led_by_1: newAwayLed,
                recorded_at: nowIso,
              },
              { onConflict: "fixture_id" }
            ),
            supabase
              .from("markets")
              .update({ status: "settled", updated_at: nowIso })
              .eq("fixture_id", fix.id),
          ]);

          finished++;
          finishedCompIds.push(fix.competition_id);
        } else {
          await supabase
            .from("fixtures")
            .update({
              live_minute: targetMinute,
              live_home_score: newHomeScore,
              live_away_score: newAwayScore,
              live_home_corners: newHomeCorners,
              live_away_corners: newAwayCorners,
              home_led_by_1: newHomeLed,
              away_led_by_1: newAwayLed,
              updated_at: nowIso,
            })
            .eq("id", fix.id);

          if (
            homeGoalsAdded > 0 ||
            awayGoalsAdded > 0 ||
            homeCornersAdded > 0 ||
            awayCornersAdded > 0 ||
            targetMinute % 4 === 0
          ) {
            const inPlay = calculateAllMarketOdds({
              currentHome: newHomeScore,
              currentAway: newAwayScore,
              currentCorners: newHomeCorners + newAwayCorners,
              homeLedBy1: newHomeLed,
              awayLedBy1: newAwayLed,
              minute: targetMinute,
              lambdaHome,
              lambdaAway,
              lambdaCorners,
              margin,
            });

            const { data: markets } = await supabase
              .from("markets")
              .select("id, market_type, selections (id, code)")
              .eq("fixture_id", fix.id)
              .eq("status", "open");

            const oddsUpdates: {
              selection_id: string;
              decimal_odds: number;
              implied_probability: number;
              margin_applied: number;
              updated_at: string;
            }[] = [];

            for (const m of markets || []) {
              const marketPrices = inPlay[m.market_type];
              if (!marketPrices) continue;
              for (const s of m.selections || []) {
                const price = marketPrices[s.code];
                if (!price) continue;
                oddsUpdates.push({
                  selection_id: s.id,
                  decimal_odds: price.odds,
                  implied_probability: Number(price.prob.toFixed(5)),
                  margin_applied: margin,
                  updated_at: nowIso,
                });
              }
            }

            if (oddsUpdates.length > 0) {
              await supabase.from("odds").upsert(oddsUpdates, { onConflict: "selection_id" });
            }
          }
        }
      })
    );
  }

  const nextWaveScheduled = await scheduleNextWaveForCompetitions(finishedCompIds);
  const settlement = await settlePendingBets();
  return { started, liveCount: liveFixtures.length, finished, nextWaveScheduled, ...settlement };
}