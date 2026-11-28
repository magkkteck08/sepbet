import { NextResponse } from "next/server";
import { requireRole } from "@/modules/authentication/service";
import { createFixtureSchema } from "@/modules/fixtures/schemas";
import { createManualFixture } from "@/modules/fixtures/service";

export async function POST(request: Request) {
  try {
    const admin = await requireRole(["super_admin", "admin"]);
    const body = await request.json();
    const parsed = createFixtureSchema.safeParse(body);

    if (!parsed.success) {
      return NextResponse.json(
        { error: parsed.error.issues[0]?.message || "Invalid fixture payload" },
        { status: 400 }
      );
    }

    const fixture = await createManualFixture(admin.id, parsed.data);
    return NextResponse.json({ fixture }, { status: 201 });
  } catch (err) {
    const message = err instanceof Error ? err.message : "Failed to create fixture";
    const status = message === "UNAUTHORIZED" ? 401 : message === "FORBIDDEN" ? 403 : 400;
    return NextResponse.json({ error: message }, { status });
  }
}
