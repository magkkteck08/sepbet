export const dynamic = "force-dynamic";
export const revalidate = 0;

import { NextResponse } from "next/server";
import { createAdminClient } from "@/lib/supabase/admin";

export async function GET(request: Request) {
  try {
    const { searchParams } = new URL(request.url);
    const competitionSlug = searchParams.get("competition");
    const status = searchParams.get("status"); // scheduled | live
    const search = searchParams.get("search")?.trim().toLowerCase() || "";
    const popularOnly = searchParams.get("popular") === "true";
    const limit = Math.min(Number(searchParams.get("limit") || 40), 100);

    const supabase = createAdminClient();

    let query = supabase
      .from("fixtures")
      .select(
        `
        id,
        kickoff_at,
        round,
        status,
        live_minute,
        live_home_score,
        live_away_score, live_home_corners, live_away_corners,
        is_featured,
        competition:competitions!inner (
          id, name, slug, is_popular,
          country:countries (id, name, code)
        ),
        home_team:teams!fixtures_home_team_id_fkey (id, name, short_name, logo_url),
        away_team:teams!fixtures_away_team_id_fkey (id, name, short_name, logo_url),
        markets!inner (
          id, market_type, line, status,
          selections (
            id, code, label,
            odds (decimal_odds, implied_probability, updated_at)
          )
        )
      `
      )
      .in("status", status === "live" ? ["live"] : ["scheduled", "live"])
      .order("kickoff_at", { ascending: true })
      .limit(limit);

    if (competitionSlug) {
      query = query.eq("competition.slug", competitionSlug);
    }
    if (popularOnly) {
      query = query.eq("competition.is_popular", true);
    }

    const { data, error } = await query;
    if (error) {
      return NextResponse.json({ error: error.message }, { status: 500 });
    }

    let fixtures = data || [];
    if (search) {
      fixtures = fixtures.filter((f) => {
        const home = Array.isArray(f.home_team) ? f.home_team[0] : f.home_team;
        const away = Array.isArray(f.away_team) ? f.away_team[0] : f.away_team;
        const comp = Array.isArray(f.competition) ? f.competition[0] : f.competition;
        return (
          home?.name?.toLowerCase().includes(search) ||
          away?.name?.toLowerCase().includes(search) ||
          comp?.name?.toLowerCase().includes(search)
        );
      });
    }

    return NextResponse.json({ count: fixtures.length, fixtures });
  } catch (err) {
    const message = err instanceof Error ? err.message : "Failed to load sportsbook";
    return NextResponse.json({ error: message }, { status: 500 });
  }
}
