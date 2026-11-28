import { NextResponse } from "next/server";
import { requireRole } from "@/modules/authentication/service";
import { depositRequestSchema } from "@/modules/wallet/schemas";
import { createDepositRequest } from "@/modules/wallet/service";

export async function POST(request: Request) {
  try {
    const user = await requireRole(["super_admin", "admin", "customer"]);
    const body = await request.json();
    const parsed = depositRequestSchema.safeParse(body);

    if (!parsed.success) {
      return NextResponse.json(
        { error: parsed.error.issues[0]?.message || "Invalid deposit request" },
        { status: 400 }
      );
    }

    const deposit = await createDepositRequest({
      userId: user.id,
      amount: parsed.data.amount,
      method: parsed.data.method,
      txReference: parsed.data.txReference,
      proofUrl: parsed.data.proofUrl || undefined,
    });

    return NextResponse.json({ deposit }, { status: 201 });
  } catch (err) {
    const message = err instanceof Error ? err.message : "Deposit request failed";
    const status = message === "UNAUTHORIZED" ? 401 : message === "FORBIDDEN" ? 403 : 400;
    return NextResponse.json({ error: message }, { status });
  }
}
