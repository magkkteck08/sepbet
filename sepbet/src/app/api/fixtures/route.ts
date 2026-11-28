import { NextResponse } from "next/server";
import { createAdminClient } from "@/lib/supabase/admin";

export async function GET(request: Request) {
  try {
    const { searchParams } = new URL(request.url);
    const competitionSlug = searchParams.get("competition");
    const status = searchParams.get("status");
    const limit = Math.min(Number(searchParams.get("limit") || 50), 200);

    const supabase = createAdminClient();

    let query = supabase
      .from("fixtures")
      .select(
        `
        id,
        kickoff_at,
        round,
        status,
        is_featured,
        competition:competitions!inner (id, name, slug, country:countries (name, code)),
        home_team:teams!fixtures_home_team_id_fkey (id, name, short_name, logo_url),
        away_team:teams!fixtures_away_team_id_fkey (id, name, short_name, logo_url),
        match_results (home_score, away_score, half_time_home, half_time_away)
      `
      )
      .order("kickoff_at", { ascending: true })
      .limit(limit);

    if (competitionSlug) {
      query = query.eq("competition.slug", competitionSlug);
    }
    if (status) {
      query = query.eq("status", status);
    }

    const { data, error } = await query;
    if (error) {
      return NextResponse.json({ error: error.message }, { status: 500 });
    }

    return NextResponse.json({ count: data?.length ?? 0, fixtures: data ?? [] });
  } catch (err) {
    const message = err instanceof Error ? err.message : "Failed to load fixtures";
    return NextResponse.json({ error: message }, { status: 500 });
  }
}
