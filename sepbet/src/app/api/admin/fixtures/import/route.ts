import { NextResponse } from "next/server";
import { requireRole } from "@/modules/authentication/service";
import { importJsonSchema } from "@/modules/fixtures/schemas";
import { importOpenFootballDataset } from "@/modules/fixtures/importer";

export async function POST(request: Request) {
  try {
    await requireRole(["super_admin", "admin"]);
    const body = await request.json();
    const parsed = importJsonSchema.safeParse(body);

    if (!parsed.success) {
      return NextResponse.json(
        { error: parsed.error.issues[0]?.message || "Invalid import dataset" },
        { status: 400 }
      );
    }

    const summary = await importOpenFootballDataset({
      competitionSlug: parsed.data.competitionSlug,
      seasonName: parsed.data.seasonName,
      dataset: { matches: parsed.data.matches },
    });

    return NextResponse.json({ summary });
  } catch (err) {
    const message = err instanceof Error ? err.message : "Import failed";
    const status = message === "UNAUTHORIZED" ? 401 : message === "FORBIDDEN" ? 403 : 400;
    return NextResponse.json({ error: message }, { status });
  }
}
