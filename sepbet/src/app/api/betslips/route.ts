import { NextResponse } from "next/server";
import { getCurrentUser } from "@/modules/authentication/service";
import { saveBetSlipSchema } from "@/modules/betting/schemas";
import { saveBetSlip } from "@/modules/betting/service";

export async function POST(request: Request) {
  try {
    const user = await getCurrentUser();
    const body = await request.json();
    const parsed = saveBetSlipSchema.safeParse(body);

    if (!parsed.success) {
      return NextResponse.json(
        { error: parsed.error.issues[0]?.message || "Invalid bet slip" },
        { status: 400 }
      );
    }

    const slip = await saveBetSlip({
      userId: user?.id ?? null,
      selectionIds: parsed.data.selectionIds,
      stake: parsed.data.stake,
    });

    return NextResponse.json({ slip }, { status: 201 });
  } catch (err) {
    const message = err instanceof Error ? err.message : "Failed to save bet slip";
    return NextResponse.json({ error: message }, { status: 400 });
  }
}
