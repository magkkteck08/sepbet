export const dynamic = "force-dynamic";
export const revalidate = 0;

import { createAdminClient } from "@/lib/supabase/admin";
import { PLATFORM_CONFIG } from "@/lib/config";
import { getCurrentUser } from "@/modules/authentication/service";
import { getCountriesWithCompetitions } from "@/modules/football/service";
import {
  SportsbookShell,
  type SportsbookFixture,
} from "@/components/sportsbook/SportsbookShell";



export default async function HomePage() {
  const [countries, currentUser] = await Promise.all([
    getCountriesWithCompetitions(),
    getCurrentUser(),
  ]);

  const supabase = createAdminClient();

  let userSummary: {
    id: string;
    username: string;
    role: "super_admin" | "admin" | "customer";
    balance: number;
    currency: string;
  } | null = null;

  if (currentUser) {
    const { data: wallet } = await supabase
      .from("wallets")
      .select("balance, currency")
      .eq("user_id", currentUser.id)
      .maybeSingle();

    userSummary = {
      id: currentUser.id,
      username: currentUser.username,
      role: currentUser.role,
      balance: Number(wallet?.balance ?? 0),
      currency: wallet?.currency ?? PLATFORM_CONFIG.defaultCurrency,
    };
  }

  const { data: initialFixtures } = await supabase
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
    .eq("competition.is_popular", true)
    .in("status", ["scheduled", "live"])
    .order("kickoff_at", { ascending: true })
    .limit(40);

  return (
    <SportsbookShell
      appName={PLATFORM_CONFIG.appName}
      countries={countries}
      initialFixtures={(initialFixtures as unknown as SportsbookFixture[]) || []}
      user={userSummary}
    />
  );
}

