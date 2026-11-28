import crypto from "crypto";
import { createAdminClient } from "@/lib/supabase/admin";
import { PLATFORM_CONFIG } from "@/lib/config";

function generateBetCode(): string {
  const digits = crypto.randomInt(10000000, 99999999);
  return `${PLATFORM_CONFIG.betCodePrefix}-${digits}`;
}

interface VerifiedSelection {
  selection_id: string;
  market_id: string;
  fixture_id: string;
  odds: number;
}

async function verifySelections(selectionIds: string[]): Promise<{
  verified: VerifiedSelection[];
  combinedOdds: number;
}> {
  const uniqueIds = Array.from(new Set(selectionIds));
  const supabase = createAdminClient();

  const { data: rows, error } = await supabase
    .from("selections")
    .select(
      `
      id,
      market:markets!inner (
        id,
        status,
        fixture:fixtures!inner (
          id,
          status
        )
      ),
      odds (decimal_odds)
    `
    )
    .in("id", uniqueIds);

  if (error || !rows || rows.length !== uniqueIds.length) {
    throw new Error("One or more selections are invalid or no longer available");
  }

  const seenFixtures = new Set<string>();
  const verified: VerifiedSelection[] = [];
  let combinedOdds = 1;

  for (const row of rows) {
    const market = Array.isArray(row.market) ? row.market[0] : row.market;
    const fixture = Array.isArray(market?.fixture) ? market.fixture[0] : market?.fixture;
    const oddObj = Array.isArray(row.odds) ? row.odds[0] : row.odds;

    if (!market || !fixture || !oddObj) {
      throw new Error("Selection pricing is unavailable");
    }
    if (market.status !== "open") {
      throw new Error("One or more selected markets are currently suspended");
    }
    if (!["scheduled", "live"].includes(fixture.status)) {
      throw new Error("One or more selected matches are no longer open for betting");
    }
    if (seenFixtures.has(fixture.id)) {
      throw new Error("Cannot combine multiple selections from the same match");
    }

    seenFixtures.add(fixture.id);
    const decimalOdds = Number(oddObj.decimal_odds);
    combinedOdds *= decimalOdds;

    verified.push({
      selection_id: row.id,
      market_id: market.id,
      fixture_id: fixture.id,
      odds: decimalOdds,
    });
  }

  return {
    verified,
    combinedOdds: Number(combinedOdds.toFixed(3)),
  };
}

export async function saveBetSlip(params: {
  userId: string | null;
  selectionIds: string[];
  stake: number;
}) {
  const { verified, combinedOdds } = await verifySelections(params.selectionIds);
  const potentialReturn = Number((params.stake * combinedOdds).toFixed(2));
  const betCode = generateBetCode();
  const supabase = createAdminClient();

  const { data: slip, error: slipErr } = await supabase
    .from("bet_slips")
    .insert({
      bet_code: betCode,
      user_id: params.userId,
      stake: params.stake,
      combined_odds: combinedOdds,
      potential_return: potentialReturn,
      status: "saved",
    })
    .select("id, bet_code, stake, combined_odds, potential_return, status, created_at")
    .single();

  if (slipErr || !slip) {
    throw new Error(slipErr?.message || "Failed to save bet slip");
  }

  const { error: selErr } = await supabase.from("bet_selections").insert(
    verified.map((v) => ({
      bet_slip_id: slip.id,
      fixture_id: v.fixture_id,
      market_id: v.market_id,
      selection_id: v.selection_id,
      odds_at_selection: v.odds,
    }))
  );

  if (selErr) {
    throw new Error(selErr.message);
  }

  return slip;
}

export async function getBetSlipByCode(rawCode: string) {
  const code = rawCode.trim().toUpperCase();
  const supabase = createAdminClient();

  const { data: slip, error } = await supabase
    .from("bet_slips")
    .select(
      `
      id,
      bet_code,
      stake,
      combined_odds,
      potential_return,
      status,
      created_at,
      bet_selections (
        id,
        odds_at_selection,
        fixture:fixtures (
          id,
          kickoff_at,
          status,
          competition:competitions (name),
          home_team:teams!fixtures_home_team_id_fkey (name),
          away_team:teams!fixtures_away_team_id_fkey (name)
        ),
        market:markets (id, market_type, line, status),
        selection:selections (id, code, label, odds (decimal_odds))
      )
    `
    )
    .eq("bet_code", code)
    .maybeSingle();

  if (error) throw new Error(error.message);
  return slip;
}

export async function placeBet(params: {
  userId: string;
  selectionIds: string[];
  stake: number;
  expectedCombinedOdds?: number;
}) {
  const { verified, combinedOdds } = await verifySelections(params.selectionIds);

  // Stale-odds guard (>2% drift)
  if (
    params.expectedCombinedOdds &&
    Math.abs(combinedOdds - params.expectedCombinedOdds) / params.expectedCombinedOdds > 0.02
  ) {
    throw new Error(
      `Odds have changed to ${combinedOdds.toFixed(2)}. Please review and confirm your bet.`
    );
  }

  const potentialReturn = Number((params.stake * combinedOdds).toFixed(2));
  const betCode = generateBetCode();
  const supabase = createAdminClient();

  const { data, error } = await supabase.rpc("place_bet_atomic", {
    p_user_id: params.userId,
    p_bet_code: betCode,
    p_stake: params.stake,
    p_combined_odds: combinedOdds,
    p_potential_return: potentialReturn,
    p_selections: verified,
  });

  if (error) {
    throw new Error(error.message);
  }

  return data as {
    bet_id: string;
    bet_slip_id: string;
    bet_code: string;
    transaction_id: string;
    new_balance: number;
  };
}
