import { createAdminClient } from "@/lib/supabase/admin";

export function normalizeTeamName(name: string): string {
  return name
    .toLowerCase()
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .replace(/\b(fc|cf|sc|ac|as|afc|ssc|rcd|ud|cd|sd|sv|vfl|vfb|tsg|rb|fsv|bsc|fk|sk)\b/g, "")
    .replace(/[^a-z0-9]+/g, " ")
    .trim();
}

export async function getCountriesWithCompetitions() {
  const supabase = createAdminClient();
  const { data, error } = await supabase
    .from("countries")
    .select(
      `
      id,
      name,
      code,
      sort_order,
      competitions (
        id,
        name,
        slug,
        openfootball_code,
        tier,
        is_popular,
        is_active
      )
    `
    )
    .eq("is_active", true)
    .order("sort_order", { ascending: true });

  if (error) throw new Error(error.message);

  return (data || []).map((country) => ({
    ...country,
    competitions: (country.competitions || [])
      .filter((c) => c.is_active)
      .sort((a, b) => a.tier - b.tier),
  }));
}

export async function upsertTeam(countryId: string, name: string) {
  const supabase = createAdminClient();
  const normalized = normalizeTeamName(name) || name.toLowerCase().trim();

  const { data, error } = await supabase
    .from("teams")
    .upsert(
      {
        country_id: countryId,
        name: name.trim(),
        normalized_name: normalized,
      },
      { onConflict: "country_id,normalized_name" }
    )
    .select("id, name, normalized_name")
    .single();

  if (error || !data) {
    throw new Error(`Team upsert failed (${name}): ${error?.message}`);
  }

  // Ensure team has a baseline SmartOdds rating row
  await supabase
    .from("team_ratings")
    .upsert({ team_id: data.id }, { onConflict: "team_id", ignoreDuplicates: true });

  return data;
}
