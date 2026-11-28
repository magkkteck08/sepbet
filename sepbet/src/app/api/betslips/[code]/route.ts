import { NextResponse } from "next/server";
import { getBetSlipByCode } from "@/modules/betting/service";

export async function GET(
  _request: Request,
  context: { params: Promise<{ code: string }> }
) {
  try {
    const { code } = await context.params;
    const slip = await getBetSlipByCode(code);

    if (!slip) {
      return NextResponse.json({ error: "Bet code not found" }, { status: 404 });
    }

    return NextResponse.json({ slip });
  } catch (err) {
    const message = err instanceof Error ? err.message : "Failed to retrieve bet slip";
    return NextResponse.json({ error: message }, { status: 500 });
  }
}
