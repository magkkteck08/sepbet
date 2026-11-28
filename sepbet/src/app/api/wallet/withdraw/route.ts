import { NextResponse } from "next/server";
import { requireRole } from "@/modules/authentication/service";
import { withdrawalRequestSchema } from "@/modules/wallet/schemas";
import { createWithdrawalRequest } from "@/modules/wallet/service";

export async function POST(request: Request) {
  try {
    const user = await requireRole(["super_admin", "admin", "customer"]);
    const body = await request.json();
    const parsed = withdrawalRequestSchema.safeParse(body);

    if (!parsed.success) {
      return NextResponse.json(
        { error: parsed.error.issues[0]?.message || "Invalid withdrawal request" },
        { status: 400 }
      );
    }

    const result = await createWithdrawalRequest({
      userId: user.id,
      amount: parsed.data.amount,
      destination: parsed.data.destination,
    });

    return NextResponse.json({ withdrawal: result }, { status: 201 });
  } catch (err) {
    const message = err instanceof Error ? err.message : "Withdrawal request failed";
    const status = message === "UNAUTHORIZED" ? 401 : message === "FORBIDDEN" ? 403 : 400;
    return NextResponse.json({ error: message }, { status });
  }
}
