import dotenv from "dotenv"; dotenv.config({ path: ".env.local" }); dotenv.config();
import { createAdminClient } from "../src/lib/supabase/admin";

const SEED_DATA = [
  {
    name: "England",
    code: "ENG",
    sort_order: 1,
    competitions: [
      { name: "Premier League", slug: "england-premier-league", openfootball_code: "en.1", tier: 1, is_popular: true },
      { name: "Championship", slug: "england-championship", openfootball_code: "en.2", tier: 2, is_popular: true },
      { name: "League One", slug: "england-league-one", openfootball_code: "en.3", tier: 3, is_popular: false },
      { name: "League Two", slug: "england-league-two", openfootball_code: "en.4", tier: 4, is_popular: false },
      { name: "National League", slug: "england-national-league", openfootball_code: "en.5", tier: 5, is_popular: false },
    ],
  },
  {
    name: "France",
    code: "FRA",
    sort_order: 2,
    competitions: [
      { name: "Ligue 1", slug: "france-ligue-1", openfootball_code: "fr.1", tier: 1, is_popular: true },
      { name: "Ligue 2", slug: "france-ligue-2", openfootball_code: "fr.2", tier: 2, is_popular: false },
      { name: "Championnat National", slug: "france-championnat-national", openfootball_code: "fr.3", tier: 3, is_popular: false },
    ],
  },
  {
    name: "Germany",
    code: "GER",
    sort_order: 3,
    competitions: [
      { name: "Bundesliga", slug: "germany-bundesliga", openfootball_code: "de.1", tier: 1, is_popular: true },
      { name: "2. Bundesliga", slug: "germany-2-bundesliga", openfootball_code: "de.2", tier: 2, is_popular: false },
      { name: "3. Liga", slug: "germany-3-liga", openfootball_code: "de.3", tier: 3, is_popular: false },
    ],
  },
  {
    name: "Spain",
    code: "ESP",
    sort_order: 4,
    competitions: [
      { name: "La Liga", slug: "spain-la-liga", openfootball_code: "es.1", tier: 1, is_popular: true },
      { name: "Segunda División", slug: "spain-segunda-division", openfootball_code: "es.2", tier: 2, is_popular: false },
      { name: "Primera Federación", slug: "spain-primera-federacion", openfootball_code: "es.3", tier: 3, is_popular: false },
    ],
  },
  {
    name: "Italy",
    code: "ITA",
    sort_order: 5,
    competitions: [
      { name: "Serie A", slug: "italy-serie-a", openfootball_code: "it.1", tier: 1, is_popular: true },
      { name: "Serie B", slug: "italy-serie-b", openfootball_code: "it.2", tier: 2, is_popular: false },
      { name: "Serie C", slug: "italy-serie-c", openfootball_code: "it.3", tier: 3, is_popular: false },
    ],
  },
];

async function seed() {
  const supabase = createAdminClient();
  console.log("Seeding countries, competitions, and 2026-27 seasons...");

  for (const country of SEED_DATA) {
    const { data: countryRow, error: countryErr } = await supabase
      .from("countries")
      .upsert(
        { name: country.name, code: country.code, sort_order: country.sort_order, is_active: true },
        { onConflict: "code" }
      )
      .select("id, name")
      .single();

    if (countryErr || !countryRow) {
      throw new Error(`Country upsert failed (${country.name}): ${countryErr?.message}`);
    }

    for (const comp of country.competitions) {
      const { data: compRow, error: compErr } = await supabase
        .from("competitions")
        .upsert(
          {
            country_id: countryRow.id,
            name: comp.name,
            slug: comp.slug,
            openfootball_code: comp.openfootball_code,
            tier: comp.tier,
            is_popular: comp.is_popular,
            is_active: true,
          },
          { onConflict: "slug" }
        )
        .select("id, name")
        .single();

      if (compErr || !compRow) {
        throw new Error(`Competition upsert failed (${comp.name}): ${compErr?.message}`);
      }

      const { error: seasonErr } = await supabase.from("seasons").upsert(
        {
          competition_id: compRow.id,
          name: "2026-27",
          start_date: "2026-08-01",
          end_date: "2027-05-31",
          is_current: true,
        },
        { onConflict: "competition_id,name" }
      );

      if (seasonErr) {
        throw new Error(`Season upsert failed (${comp.name}): ${seasonErr.message}`);
      }
    }

    console.log(`✓ ${country.name} (${country.competitions.length} competitions)`);
  }

  console.log("Seed complete: 5 countries, 17 competitions, 17 seasons.");
}

seed().catch((err) => {
  console.error("Seed failed:", err);
  process.exit(1);
});

