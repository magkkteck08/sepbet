import { NextResponse } from "next/server";
import { getCountriesWithCompetitions } from "@/modules/football/service";

export async function GET() {
  try {
    const countries = await getCountriesWithCompetitions();
    return NextResponse.json({ countries });
  } catch (err) {
    const message = err instanceof Error ? err.message : "Failed to load countries";
    return NextResponse.json({ error: message }, { status: 500 });
  }
}
