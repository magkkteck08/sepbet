import { NextResponse } from "next/server";
import { requireRole } from "@/modules/authentication/service";
import { recordResultSchema } from "@/modules/fixtures/schemas";
import { recordMatchResult } from "@/modules/fixtures/service";

export async function POST(
  request: Request,
  context: { params: Promise<{ id: string }> }
) {
  try {
    const admin = await requireRole(["super_admin", "admin"]);
    const { id } = await context.params;
    const body = await request.json();
    const parsed = recordResultSchema.safeParse(body);

    if (!parsed.success) {
      return NextResponse.json(
        { error: parsed.error.issues[0]?.message || "Invalid result payload" },
        { status: 400 }
      );
    }

    const result = await recordMatchResult(admin.id, id, parsed.data);
    return NextResponse.json({ result });
  } catch (err) {
    const message = err instanceof Error ? err.message : "Failed to record result";
    const status = message === "UNAUTHORIZED" ? 401 : message === "FORBIDDEN" ? 403 : 400;
    return NextResponse.json({ error: message }, { status });
  }
}
