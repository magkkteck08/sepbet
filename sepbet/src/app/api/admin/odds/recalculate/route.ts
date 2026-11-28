import { NextResponse } from "next/server";
import { requireRole } from "@/modules/authentication/service";
import { recalculateStatsAndRatings } from "@/modules/statistics/engine";
import { generateOddsForUpcomingFixtures } from "@/modules/odds/engine";

export async function POST(request: Request) {
  try {
    await requireRole(["super_admin", "admin"]);
    const body = await request.json().catch(() => ({}));
    const limit = typeof body.limit === "number" ? Math.min(body.limit, 300) : 120;
    const margin = typeof body.margin === "number" ? Math.max(0.01, Math.min(body.margin, 0.2)) : undefined;

    const stats = await recalculateStatsAndRatings();
    const odds = await generateOddsForUpcomingFixtures({
      limit,
      margin,
      reason: "admin_recalc",
    });

    return NextResponse.json({ stats, odds });
  } catch (err) {
    const message = err instanceof Error ? err.message : "Odds recalculation failed";
    const status = message === "UNAUTHORIZED" ? 401 : message === "FORBIDDEN" ? 403 : 500;
    return NextResponse.json({ error: message }, { status });
  }
}
