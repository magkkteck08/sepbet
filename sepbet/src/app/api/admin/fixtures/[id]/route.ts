import { NextResponse } from "next/server";
import { requireRole } from "@/modules/authentication/service";
import { updateFixtureSchema } from "@/modules/fixtures/schemas";
import { updateFixture } from "@/modules/fixtures/service";

export async function PATCH(
  request: Request,
  context: { params: Promise<{ id: string }> }
) {
  try {
    const admin = await requireRole(["super_admin", "admin"]);
    const { id } = await context.params;
    const body = await request.json();
    const parsed = updateFixtureSchema.safeParse(body);

    if (!parsed.success) {
      return NextResponse.json(
        { error: parsed.error.issues[0]?.message || "Invalid update payload" },
        { status: 400 }
      );
    }

    const fixture = await updateFixture(admin.id, id, parsed.data);
    return NextResponse.json({ fixture });
  } catch (err) {
    const message = err instanceof Error ? err.message : "Failed to update fixture";
    const status = message === "UNAUTHORIZED" ? 401 : message === "FORBIDDEN" ? 403 : 400;
    return NextResponse.json({ error: message }, { status });
  }
}
