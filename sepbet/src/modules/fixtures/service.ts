import { createAdminClient } from "@/lib/supabase/admin";
import { normalizeTeamName, upsertTeam } from "@/modules/football/service";

async function logAudit(
  actorId: string,
  action: string,
  entityId: string,
  details: Record<string, unknown>
) {
  const supabase = createAdminClient();
  await supabase.from("audit_logs").insert({
    actor_id: actorId,
    action,
    entity_type: "fixture",
    entity_id: entityId,
    details,
  });
}

export async function createManualFixture(
  actorId: string,
  input: {
    competitionId: string;
    seasonId?: string;
    homeTeamName: string;
    awayTeamName: string;
    kickoffAt: string;
    round?: string;
    isFeatured?: boolean;
  }
) {
  const supabase = createAdminClient();

  const { data: comp, error: compErr } = await supabase
    .from("competitions")
    .select("id, slug, country_id")
    .eq("id", input.competitionId)
    .single();

  if (compErr || !comp) {
    throw new Error("Competition not found");
  }

  let seasonId = input.seasonId ?? null;
  if (!seasonId) {
    const { data: currentSeason } = await supabase
      .from("seasons")
      .select("id")
      .eq("competition_id", comp.id)
      .eq("is_current", true)
      .order("created_at", { ascending: false })
      .limit(1)
      .maybeSingle();
    seasonId = currentSeason?.id ?? null;
  }

  const homeTeam = await upsertTeam(comp.country_id, input.homeTeamName);
  const awayTeam = await upsertTeam(comp.country_id, input.awayTeamName);

  if (homeTeam.id === awayTeam.id) {
    throw new Error("Home and away teams resolve to the same club");
  }

  const datePart = input.kickoffAt.slice(0, 10);
  const externalKey = `manual:${comp.slug}:${datePart}:${normalizeTeamName(homeTeam.name)}:${normalizeTeamName(awayTeam.name)}`;

  const { data: fixture, error } = await supabase
    .from("fixtures")
    .insert({
      competition_id: comp.id,
      season_id: seasonId,
      home_team_id: homeTeam.id,
      away_team_id: awayTeam.id,
      kickoff_at: input.kickoffAt,
      round: input.round || "Manual",
      status: "scheduled",
      is_featured: Boolean(input.isFeatured),
      external_key: externalKey,
    })
    .select("id, kickoff_at, status, round, is_featured")
    .single();

  if (error || !fixture) {
    if (error?.code === "23505") {
      throw new Error("Duplicate fixture detected for these teams on this date");
    }
    throw new Error(error?.message || "Failed to create fixture");
  }

  await logAudit(actorId, "fixture.create", fixture.id, {
    homeTeam: homeTeam.name,
    awayTeam: awayTeam.name,
    kickoffAt: input.kickoffAt,
  });

  return fixture;
}

export async function updateFixture(
  actorId: string,
  fixtureId: string,
  updates: {
    kickoffAt?: string;
    round?: string | null;
    status?: "scheduled" | "live" | "finished" | "postponed" | "cancelled";
    isFeatured?: boolean;
  }
) {
  const supabase = createAdminClient();

  const payload: Record<string, unknown> = { updated_at: new Date().toISOString() };
  if (updates.kickoffAt !== undefined) payload.kickoff_at = updates.kickoffAt;
  if (updates.round !== undefined) payload.round = updates.round;
  if (updates.status !== undefined) payload.status = updates.status;
  if (updates.isFeatured !== undefined) payload.is_featured = updates.isFeatured;

  const { data, error } = await supabase
    .from("fixtures")
    .update(payload)
    .eq("id", fixtureId)
    .select("id, kickoff_at, status, round, is_featured")
    .single();

  if (error || !data) {
    throw new Error(error?.message || "Fixture not found");
  }

  // Suspend open markets if match is postponed or cancelled
  if (updates.status === "postponed" || updates.status === "cancelled") {
    await supabase
      .from("markets")
      .update({ status: "suspended", updated_at: new Date().toISOString() })
      .eq("fixture_id", fixtureId)
      .eq("status", "open");
  }

  await logAudit(actorId, "fixture.update", fixtureId, updates);
  return data;
}

export async function recordMatchResult(
  actorId: string,
  fixtureId: string,
  input: {
    homeScore: number;
    awayScore: number;
    halfTimeHome?: number | null;
    halfTimeAway?: number | null;
  }
) {
  const supabase = createAdminClient();

  const { data: fixture, error: fixErr } = await supabase
    .from("fixtures")
    .select("id, status")
    .eq("id", fixtureId)
    .single();

  if (fixErr || !fixture) {
    throw new Error("Fixture not found");
  }

  const { data: result, error: resErr } = await supabase
    .from("match_results")
    .upsert(
      {
        fixture_id: fixtureId,
        home_score: input.homeScore,
        away_score: input.awayScore,
        half_time_home: input.halfTimeHome ?? null,
        half_time_away: input.halfTimeAway ?? null,
        recorded_by: actorId,
        recorded_at: new Date().toISOString(),
      },
      { onConflict: "fixture_id" }
    )
    .select("id, fixture_id, home_score, away_score, recorded_at")
    .single();

  if (resErr || !result) {
    throw new Error(resErr?.message || "Failed to record match result");
  }

  await supabase
    .from("fixtures")
    .update({ status: "finished", updated_at: new Date().toISOString() })
    .eq("id", fixtureId);

  await supabase
    .from("markets")
    .update({ status: "settled", updated_at: new Date().toISOString() })
    .eq("fixture_id", fixtureId);

  await logAudit(actorId, "fixture.record_result", fixtureId, input);
  return result;
}
