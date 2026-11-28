import { NextResponse } from "next/server";
import { createAdminClient } from "@/lib/supabase/admin";

export async function GET(request: Request) {
  try {
    const { searchParams } = new URL(request.url);
    const competitionSlug = searchParams.get("competition") || "england-premier-league";

    const supabase = createAdminClient();

    const { data: comp, error: compErr } = await supabase
      .from("competitions")
      .select("id, name, slug")
      .eq("slug", competitionSlug)
      .single();

    if (compErr || !comp) {
      return NextResponse.json({ error: "Competition not found" }, { status: 404 });
    }

    const { data: season } = await supabase
      .from("seasons")
      .select("id, name")
      .eq("competition_id", comp.id)
      .order("name", { ascending: false })
      .limit(1)
      .maybeSingle();

    if (!season) {
      return NextResponse.json({ competition: comp, standings: [] });
    }

    const { data: rows, error } = await supabase
      .from("team_statistics")
      .select(
        `
        played, won, drawn, lost, goals_for, goals_against, points, recent_form,
        team:teams (
          id, name,
          rating:team_ratings (elo_rating, attack_strength, defense_strength)
        )
      `
      )
      .eq("season_id", season.id)
      .order("points", { ascending: false })
      .order("goals_for", { ascending: false });

    if (error) {
      return NextResponse.json({ error: error.message }, { status: 500 });
    }

    const standings = (rows || [])
      .map((r) => ({
        ...r,
        goal_difference: r.goals_for - r.goals_against,
      }))
      .sort((a, b) => b.points - a.points || b.goal_difference - a.goal_difference || b.goals_for - a.goals_for);

    return NextResponse.json({
      competition: comp,
      season: season.name,
      count: standings.length,
      standings,
    });
  } catch (err) {
    const message = err instanceof Error ? err.message : "Failed to load standings";
    return NextResponse.json({ error: message }, { status: 500 });
  }
}
