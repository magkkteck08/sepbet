import { createAdminClient } from "@/lib/supabase/admin";
import { normalizeTeamName, upsertTeam } from "@/modules/football/service";

export interface OpenFootballMatch {
  round?: string;
  date: string;
  time?: string;
  team1: string;
  team2: string;
  score?: {
    ft?: [number, number];
    ht?: [number, number];
  };
}

export interface OpenFootballDataset {
  name?: string;
  matches: OpenFootballMatch[];
}

export interface ImportSummary {
  competition: string;
  season: string;
  processed: number;
  insertedOrUpdated: number;
  resultsSynced: number;
  skipped: number;
}

const SEASON_FALLBACKS = ["2026-27", "2025-26", "2024-25"];

export async function fetchOpenFootballJson(
  openfootballCode: string,
  preferredSeason = "2026-27"
): Promise<{ dataset: OpenFootballDataset; sourceSeason: string } | null> {
  const seasonsToTry = [
    preferredSeason,
    ...SEASON_FALLBACKS.filter((s) => s !== preferredSeason),
  ];

  for (const season of seasonsToTry) {
    const url = `https://raw.githubusercontent.com/openfootball/football.json/master/${season}/${openfootballCode}.json`;
    const res = await fetch(url);
    if (res.ok) {
      const dataset = (await res.json()) as OpenFootballDataset;
      if (dataset && Array.isArray(dataset.matches)) {
        return { dataset, sourceSeason: season };
      }
    }
  }
  return null;
}

function buildKickoffIso(dateStr: string, timeStr?: string): string | null {
  if (!dateStr || !/^\d{4}-\d{2}-\d{2}$/.test(dateStr.trim())) return null;
  const cleanTime =
    timeStr && /^\d{2}:\d{2}/.test(timeStr.trim()) ? timeStr.trim().slice(0, 5) : "15:00";
  const iso = `${dateStr.trim()}T${cleanTime}:00Z`;
  const parsed = new Date(iso);
  return Number.isNaN(parsed.getTime()) ? null : parsed.toISOString();
}

export async function importOpenFootballDataset(params: {
  competitionSlug: string;
  dataset: OpenFootballDataset;
  seasonName?: string;
}): Promise<ImportSummary> {
  const supabase = createAdminClient();
  const seasonName = params.seasonName || "2026-27";

  const { data: comp, error: compErr } = await supabase
    .from("competitions")
    .select("id, name, slug, country_id")
    .eq("slug", params.competitionSlug)
    .single();

  if (compErr || !comp) {
    throw new Error(`Competition not found: ${params.competitionSlug}`);
  }

  // Ensure season exists
  const { data: seasonRow, error: seasonErr } = await supabase
    .from("seasons")
    .upsert(
      { competition_id: comp.id, name: seasonName, is_current: true },
      { onConflict: "competition_id,name" }
    )
    .select("id")
    .single();

  if (seasonErr || !seasonRow) {
    throw new Error(`Season upsert failed: ${seasonErr?.message}`);
  }

  // Cache team lookups in memory for this import batch
  const teamCache = new Map<string, string>();

  async function resolveTeamId(teamName: string): Promise<string> {
    const norm = normalizeTeamName(teamName) || teamName.toLowerCase().trim();
    const cached = teamCache.get(norm);
    if (cached) return cached;
    const team = await upsertTeam(comp!.country_id, teamName);
    teamCache.set(norm, team.id);
    return team.id;
  }

  let processed = 0;
  let insertedOrUpdated = 0;
  let resultsSynced = 0;
  let skipped = 0;

  for (const match of params.dataset.matches) {
    processed++;
    const kickoffAt = buildKickoffIso(match.date, match.time);
    if (!kickoffAt || !match.team1 || !match.team2 || match.team1 === match.team2) {
      skipped++;
      continue;
    }

    const homeTeamId = await resolveTeamId(match.team1);
    const awayTeamId = await resolveTeamId(match.team2);

    const homeNorm = normalizeTeamName(match.team1);
    const awayNorm = normalizeTeamName(match.team2);
    const externalKey = `${comp.slug}:${seasonName}:${match.date}:${homeNorm}:${awayNorm}`;

    const hasFtScore =
      Array.isArray(match.score?.ft) &&
      match.score.ft.length === 2 &&
      typeof match.score.ft[0] === "number" &&
      typeof match.score.ft[1] === "number";

    const status = hasFtScore ? "finished" : "scheduled";

    const { data: fixtureRow, error: fixErr } = await supabase
      .from("fixtures")
      .upsert(
        {
          competition_id: comp.id,
          season_id: seasonRow.id,
          home_team_id: homeTeamId,
          away_team_id: awayTeamId,
          kickoff_at: kickoffAt,
          round: match.round || null,
          status,
          external_key: externalKey,
        },
        { onConflict: "external_key" }
      )
      .select("id")
      .single();

    if (fixErr || !fixtureRow) {
      skipped++;
      continue;
    }

    insertedOrUpdated++;

    if (hasFtScore && match.score?.ft) {
      const { error: resErr } = await supabase.from("match_results").upsert(
        {
          fixture_id: fixtureRow.id,
          home_score: match.score.ft[0],
          away_score: match.score.ft[1],
          half_time_home: match.score.ht?.[0] ?? null,
          half_time_away: match.score.ht?.[1] ?? null,
        },
        { onConflict: "fixture_id" }
      );
      if (!resErr) resultsSynced++;
    }
  }

  return {
    competition: comp.name,
    season: seasonName,
    processed,
    insertedOrUpdated,
    resultsSynced,
    skipped,
  };
}
