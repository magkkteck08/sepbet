import { createAdminClient } from "@/lib/supabase/admin";

interface FinishedFixtureRow {
  id: string;
  season_id: string | null;
  home_team_id: string;
  away_team_id: string;
  kickoff_at: string;
  match_results:
    | { home_score: number; away_score: number }
    | { home_score: number; away_score: number }[]
    | null;
}

interface TeamSeasonStat {
  team_id: string;
  season_id: string;
  played: number;
  won: number;
  drawn: number;
  lost: number;
  goals_for: number;
  goals_against: number;
  home_played: number;
  home_goals_for: number;
  home_goals_against: number;
  away_played: number;
  away_goals_for: number;
  away_goals_against: number;
  points: number;
  form: string[];
}

interface TeamAggregate {
  played: number;
  goalsFor: number;
  goalsAgainst: number;
  elo: number;
}

function expectedScore(eloA: number, eloB: number): number {
  return 1 / (1 + Math.pow(10, (eloB - eloA) / 400));
}

function clamp(val: number, min: number, max: number): number {
  return Math.max(min, Math.min(max, val));
}

export async function recalculateStatsAndRatings() {
  const supabase = createAdminClient();

  // Fetch all finished fixtures with results in chronological order (paginated)
  const allFixtures: FinishedFixtureRow[] = [];
  const pageSize = 1000;
  let from = 0;

  while (true) {
    const { data, error } = await supabase
      .from("fixtures")
      .select(
        "id, season_id, home_team_id, away_team_id, kickoff_at, match_results(home_score, away_score)"
      )
      .eq("status", "finished")
      .order("kickoff_at", { ascending: true })
      .range(from, from + pageSize - 1);

    if (error) throw new Error(`Failed to fetch fixtures: ${error.message}`);
    if (!data || data.length === 0) break;

    allFixtures.push(...(data as FinishedFixtureRow[]));
    if (data.length < pageSize) break;
    from += pageSize;
  }

  const seasonStats = new Map<string, TeamSeasonStat>();
  const teamAgg = new Map<string, TeamAggregate>();

  let totalMatches = 0;
  let totalHomeGoals = 0;
  let totalAwayGoals = 0;

  const getSeasonStat = (teamId: string, seasonId: string): TeamSeasonStat => {
    const key = `${teamId}:${seasonId}`;
    let row = seasonStats.get(key);
    if (!row) {
      row = {
        team_id: teamId,
        season_id: seasonId,
        played: 0,
        won: 0,
        drawn: 0,
        lost: 0,
        goals_for: 0,
        goals_against: 0,
        home_played: 0,
        home_goals_for: 0,
        home_goals_against: 0,
        away_played: 0,
        away_goals_for: 0,
        away_goals_against: 0,
        points: 0,
        form: [],
      };
      seasonStats.set(key, row);
    }
    return row;
  };

  const getAgg = (teamId: string): TeamAggregate => {
    let row = teamAgg.get(teamId);
    if (!row) {
      row = { played: 0, goalsFor: 0, goalsAgainst: 0, elo: 1500 };
      teamAgg.set(teamId, row);
    }
    return row;
  };

  for (const fix of allFixtures) {
    const res = Array.isArray(fix.match_results)
      ? fix.match_results[0]
      : fix.match_results;
    if (!res || typeof res.home_score !== "number" || typeof res.away_score !== "number") {
      continue;
    }

    const hg = res.home_score;
    const ag = res.away_score;
    totalMatches++;
    totalHomeGoals += hg;
    totalAwayGoals += ag;

    // 1. Update season standings & splits
    if (fix.season_id) {
      const hStat = getSeasonStat(fix.home_team_id, fix.season_id);
      const aStat = getSeasonStat(fix.away_team_id, fix.season_id);

      hStat.played++;
      hStat.home_played++;
      hStat.goals_for += hg;
      hStat.goals_against += ag;
      hStat.home_goals_for += hg;
      hStat.home_goals_against += ag;

      aStat.played++;
      aStat.away_played++;
      aStat.goals_for += ag;
      aStat.goals_against += hg;
      aStat.away_goals_for += ag;
      aStat.away_goals_against += hg;

      if (hg > ag) {
        hStat.won++;
        hStat.points += 3;
        hStat.form.push("W");
        aStat.lost++;
        aStat.form.push("L");
      } else if (hg < ag) {
        aStat.won++;
        aStat.points += 3;
        aStat.form.push("W");
        hStat.lost++;
        hStat.form.push("L");
      } else {
        hStat.drawn++;
        hStat.points += 1;
        hStat.form.push("D");
        aStat.drawn++;
        aStat.points += 1;
        aStat.form.push("D");
      }
    }

    // 2. Update Elo ratings (Home advantage = +65 Elo points, K = 20 scaled by goal diff)
    const hAgg = getAgg(fix.home_team_id);
    const aAgg = getAgg(fix.away_team_id);

    hAgg.played++;
    hAgg.goalsFor += hg;
    hAgg.goalsAgainst += ag;

    aAgg.played++;
    aAgg.goalsFor += ag;
    aAgg.goalsAgainst += hg;

    const homeExpected = expectedScore(hAgg.elo + 65, aAgg.elo);
    const homeActual = hg > ag ? 1 : hg === ag ? 0.5 : 0;
    const goalDiff = Math.abs(hg - ag);
    const kMultiplier = goalDiff <= 1 ? 1 : goalDiff === 2 ? 1.5 : 1.75 + (goalDiff - 3) / 8;
    const delta = 20 * kMultiplier * (homeActual - homeExpected);

    hAgg.elo += delta;
    aAgg.elo -= delta;
  }

  // Upsert team_statistics in batches
  const statRows = Array.from(seasonStats.values()).map((s) => ({
    team_id: s.team_id,
    season_id: s.season_id,
    played: s.played,
    won: s.won,
    drawn: s.drawn,
    lost: s.lost,
    goals_for: s.goals_for,
    goals_against: s.goals_against,
    home_played: s.home_played,
    home_goals_for: s.home_goals_for,
    home_goals_against: s.home_goals_against,
    away_played: s.away_played,
    away_goals_for: s.away_goals_for,
    away_goals_against: s.away_goals_against,
    points: s.points,
    recent_form: s.form.slice(-5).join(""),
    updated_at: new Date().toISOString(),
  }));

  for (let i = 0; i < statRows.length; i += 200) {
    const { error } = await supabase
      .from("team_statistics")
      .upsert(statRows.slice(i, i + 200), { onConflict: "team_id,season_id" });
    if (error) throw new Error(`team_statistics upsert failed: ${error.message}`);
  }

  // Compute smoothed Poisson attack/defense strengths relative to global average
  const avgGoalsPerTeamMatch =
    totalMatches > 0 ? (totalHomeGoals + totalAwayGoals) / (2 * totalMatches) : 1.35;
  const globalHomeAdv =
    totalMatches > 0 && totalAwayGoals > 0
      ? clamp(totalHomeGoals / totalAwayGoals, 1.05, 1.35)
      : 1.15;

  // Bayesian prior weight (5 virtual matches at league average prevents extreme values early)
  const PRIOR_MATCHES = 5;

  const ratingRows = Array.from(teamAgg.entries()).map(([teamId, agg]) => {
    const smoothedGF =
      (agg.goalsFor + PRIOR_MATCHES * avgGoalsPerTeamMatch) / (agg.played + PRIOR_MATCHES);
    const smoothedGA =
      (agg.goalsAgainst + PRIOR_MATCHES * avgGoalsPerTeamMatch) / (agg.played + PRIOR_MATCHES);

    return {
      team_id: teamId,
      elo_rating: Number(agg.elo.toFixed(2)),
      attack_strength: Number(clamp(smoothedGF / avgGoalsPerTeamMatch, 0.45, 2.2).toFixed(3)),
      defense_strength: Number(clamp(smoothedGA / avgGoalsPerTeamMatch, 0.45, 2.2).toFixed(3)),
      home_advantage: Number(globalHomeAdv.toFixed(3)),
      updated_at: new Date().toISOString(),
    };
  });

  for (let i = 0; i < ratingRows.length; i += 200) {
    const { error } = await supabase
      .from("team_ratings")
      .upsert(ratingRows.slice(i, i + 200), { onConflict: "team_id" });
    if (error) throw new Error(`team_ratings upsert failed: ${error.message}`);
  }

  return {
    matchesProcessed: totalMatches,
    seasonStatRows: statRows.length,
    teamRatingsUpdated: ratingRows.length,
    avgGoalsPerTeamMatch: Number(avgGoalsPerTeamMatch.toFixed(3)),
    globalHomeAdvantage: Number(globalHomeAdv.toFixed(3)),
  };
}
