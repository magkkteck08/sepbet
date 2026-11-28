import { NextResponse } from "next/server";
import { requireRole } from "@/modules/authentication/service";
import { createAdminClient } from "@/lib/supabase/admin";

function evaluateFinishedLeg(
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
      return code === "1" ? hg > ag : code === "X" ? hg === ag : code === "2" ? ag > hg : false;
    case "double_chance":
      return code === "1X" ? hg >= ag : code === "X2" ? ag >= hg : code === "12" ? hg !== ag : false;
    case "over_under_05":
      return code === "O0.5" ? totalGoals >= 1 : code === "U0.5" ? totalGoals === 0 : false;
    case "over_under_15":
      return code === "O1.5" ? totalGoals >= 2 : code === "U1.5" ? totalGoals <= 1 : false;
    case "over_under":
      return code === "O2.5" ? totalGoals >= 3 : code === "U2.5" ? totalGoals <= 2 : false;
    case "btts":
      return code === "YES" ? hg >= 1 && ag >= 1 : code === "NO" ? hg === 0 || ag === 0 : false;
    case "one_up":
      return code === "1UP-H" ? Boolean(res.home_led_by_1) || hg > ag : code === "1UP-A" ? Boolean(res.away_led_by_1) || ag > hg : false;
    case "team_totals":
      return code === "HO0.5" ? hg >= 1 : code === "HO1.5" ? hg >= 2 : code === "AO0.5" ? ag >= 1 : code === "AO1.5" ? ag >= 2 : false;
    case "corners":
      return code === "CO8.5" ? totalCorners >= 9 : code === "CU8.5" ? totalCorners <= 8 : false;
    default:
      return false;
  }
}

export async function POST(
  _request: Request,
  context: { params: Promise<{ id: string }> }
) {
  try {
    const user = await requireRole(["super_admin", "admin", "customer"]);
    const { id } = await context.params;
    const supabase = createAdminClient();

    const { data: bet, error: betErr } = await supabase
      .from("bets")
      .select("id, user_id, bet_slip_id, stake, potential_return, status")
      .eq("id", id)
      .single();

    if (betErr || !bet) return NextResponse.json({ error: "Bet not found" }, { status: 404 });
    if (bet.user_id !== user.id) return NextResponse.json({ error: "Forbidden" }, { status: 403 });
    if (bet.status !== "pending") {
      return NextResponse.json({ error: "This ticket is already settled" }, { status: 400 });
    }

    const { data: legs } = await supabase
      .from("bet_selections")
      .select(
        `
        odds_at_selection,
        market:markets (market_type, status),
        selection:selections (code, odds (decimal_odds)),
        fixture:fixtures (
          id, status,
          match_results (home_score, away_score, home_corners, away_corners, home_led_by_1, away_led_by_1)
        )
      `
      )
      .eq("bet_slip_id", bet.bet_slip_id);

    if (!legs || legs.length === 0) {
      return NextResponse.json({ error: "No legs found for this bet" }, { status: 400 });
    }

    let combinedCurrentOdds = 1;

    for (const leg of legs) {
      const fix = Array.isArray(leg.fixture) ? leg.fixture[0] : leg.fixture;
      const mkt = Array.isArray(leg.market) ? leg.market[0] : leg.market;
      const sel = Array.isArray(leg.selection) ? leg.selection[0] : leg.selection;

      if (!fix || !mkt || !sel) {
        return NextResponse.json({ error: "Cash-out unavailable right now" }, { status: 400 });
      }

      if (fix.status === "finished") {
        const res = Array.isArray(fix.match_results) ? fix.match_results[0] : fix.match_results;
        if (!res || !evaluateFinishedLeg(mkt.market_type, sel.code, res)) {
          return NextResponse.json({ error: "Cash-out unavailable: a leg has already lost" }, { status: 400 });
        }
        // Won leg contributes 1.0 to remaining odds
        combinedCurrentOdds *= 1;
      } else {
        const oddRow = Array.isArray(sel.odds) ? sel.odds[0] : sel.odds;
        const liveOdds = Number(oddRow?.decimal_odds || leg.odds_at_selection);
        if (!liveOdds || liveOdds <= 1) {
          return NextResponse.json({ error: "Cash-out temporarily suspended" }, { status: 400 });
        }
        combinedCurrentOdds *= liveOdds;
      }
    }

    // Fair value minus 5% cash-out margin, capped at 98% of potential return
    const rawValue = (Number(bet.potential_return) / combinedCurrentOdds) * 0.95;
    const cashoutAmount = Number(
      Math.max(0.01, Math.min(Number(bet.potential_return) * 0.98, rawValue)).toFixed(2)
    );

    const { data, error } = await supabase.rpc("cashout_bet_atomic", {
      p_bet_id: bet.id,
      p_user_id: user.id,
      p_amount: cashoutAmount,
    });

    if (error) return NextResponse.json({ error: error.message }, { status: 400 });

    return NextResponse.json({ ok: true, cashout: data });
  } catch (err) {
    const message = err instanceof Error ? err.message : "Cash-out failed";
    const status = message === "UNAUTHORIZED" ? 401 : message === "FORBIDDEN" ? 403 : 400;
    return NextResponse.json({ error: message }, { status });
  }
}