import { NextResponse } from "next/server";
import { requireRole } from "@/modules/authentication/service";
import { placeBetSchema } from "@/modules/betting/schemas";
import { placeBet } from "@/modules/betting/service";

export async function POST(request: Request) {
  try {
    const user = await requireRole(["super_admin", "admin", "customer"]);
    const body = await request.json();
    const parsed = placeBetSchema.safeParse(body);

    if (!parsed.success) {
      return NextResponse.json(
        { error: parsed.error.issues[0]?.message || "Invalid bet payload" },
        { status: 400 }
      );
    }

    const result = await placeBet({
      userId: user.id,
      selectionIds: parsed.data.selectionIds,
      stake: parsed.data.stake,
      expectedCombinedOdds: parsed.data.expectedCombinedOdds,
    });

    return NextResponse.json({ bet: result }, { status: 201 });
  } catch (err) {
    const message = err instanceof Error ? err.message : "Failed to place bet";
    const status = message === "UNAUTHORIZED" ? 401 : message === "FORBIDDEN" ? 403 : 400;
    return NextResponse.json({ error: message }, { status });
  }
}
