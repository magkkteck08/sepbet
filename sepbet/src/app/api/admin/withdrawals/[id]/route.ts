import { NextResponse } from "next/server";
import { requireRole } from "@/modules/authentication/service";
import { createAdminClient } from "@/lib/supabase/admin";

export async function POST(
  request: Request,
  context: { params: Promise<{ id: string }> }
) {
  try {
    const admin = await requireRole(["super_admin", "admin"]);
    const { id } = await context.params;
    const body = await request.json();
    const action = body.action as "approve" | "reject";
    const note = typeof body.note === "string" ? body.note.trim() : null;

    const supabase = createAdminClient();

    if (action === "reject") {
      const { data, error } = await supabase.rpc("reject_withdrawal_atomic", {
        p_withdrawal_id: id,
        p_admin_id: admin.id,
        p_note: note,
      });
      if (error) return NextResponse.json({ error: error.message }, { status: 400 });
      return NextResponse.json({ ok: true, result: data });
    }

    if (action === "approve") {
      const { data: wd, error: fetchErr } = await supabase
        .from("withdrawals")
        .select("id, status, transaction_id")
        .eq("id", id)
        .single();

      if (fetchErr || !wd) return NextResponse.json({ error: "Withdrawal not found" }, { status: 404 });
      if (!["pending", "processing"].includes(wd.status)) {
        return NextResponse.json({ error: "Withdrawal already processed" }, { status: 400 });
      }

      await supabase
        .from("withdrawals")
        .update({ status: "approved", reviewed_by: admin.id, review_note: note, updated_at: new Date().toISOString() })
        .eq("id", id);

      if (wd.transaction_id) {
        await supabase.from("transactions").update({ status: "approved" }).eq("id", wd.transaction_id);
      }

      await supabase.from("audit_logs").insert({
        actor_id: admin.id,
        action: "withdrawal.approve",
        entity_type: "withdrawal",
        entity_id: id,
        details: { note },
      });

      return NextResponse.json({ ok: true });
    }

    return NextResponse.json({ error: "Invalid action" }, { status: 400 });
  } catch (err) {
    const message = err instanceof Error ? err.message : "Failed to process withdrawal";
    const status = message === "UNAUTHORIZED" ? 401 : message === "FORBIDDEN" ? 403 : 400;
    return NextResponse.json({ error: message }, { status });
  }
}