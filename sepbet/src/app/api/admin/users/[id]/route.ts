import { NextResponse } from "next/server";
import { requireRole } from "@/modules/authentication/service";
import { createAdminClient } from "@/lib/supabase/admin";

export async function PATCH(
  request: Request,
  context: { params: Promise<{ id: string }> }
) {
  try {
    const admin = await requireRole(["super_admin", "admin"]);
    const { id } = await context.params;
    const body = await request.json();
    const status = body.status as "active" | "suspended";

    if (!["active", "suspended"].includes(status)) {
      return NextResponse.json({ error: "Invalid status" }, { status: 400 });
    }
    if (id === admin.id && status === "suspended") {
      return NextResponse.json({ error: "You cannot suspend your own account" }, { status: 400 });
    }

    const supabase = createAdminClient();
    const { error } = await supabase
      .from("users")
      .update({ status, updated_at: new Date().toISOString() })
      .eq("id", id);

    if (error) return NextResponse.json({ error: error.message }, { status: 400 });

    await supabase.from("audit_logs").insert({
      actor_id: admin.id,
      action: `user.${status}`,
      entity_type: "user",
      entity_id: id,
      details: { status },
    });

    return NextResponse.json({ ok: true });
  } catch (err) {
    const message = err instanceof Error ? err.message : "Failed to update user";
    const status = message === "UNAUTHORIZED" ? 401 : message === "FORBIDDEN" ? 403 : 400;
    return NextResponse.json({ error: message }, { status });
  }
}