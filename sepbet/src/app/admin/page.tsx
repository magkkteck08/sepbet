import { redirect } from "next/navigation";
import { getCurrentUser } from "@/modules/authentication/service";
import { createAdminClient } from "@/lib/supabase/admin";
import { AdminDashboardClient } from "@/components/admin/AdminDashboardClient";

export default async function AdminPage() {
  const user = await getCurrentUser();
  if (!user) redirect("/login");
  if (user.role !== "super_admin" && user.role !== "admin") redirect("/");

  const supabase = createAdminClient();

  const [
    totalUsersRes,
    activeUsersRes,
    pendingDepositsRes,
    totalTxRes,
    upcomingFixRes,
    openMarketsRes,
    depositsRes,
    withdrawalsRes,
    usersRes,
    compsRes,
    auditRes,
  ] = await Promise.all([
    supabase.from("users").select("id", { count: "exact", head: true }),
    supabase.from("users").select("id", { count: "exact", head: true }).eq("status", "active"),
    supabase.from("deposits").select("id", { count: "exact", head: true }).eq("status", "pending"),
    supabase.from("transactions").select("id", { count: "exact", head: true }),
    supabase.from("fixtures").select("id", { count: "exact", head: true }).eq("status", "scheduled"),
    supabase.from("markets").select("id", { count: "exact", head: true }).eq("status", "open"),
    supabase
      .from("deposits")
      .select("id, user_id, amount, currency, method, tx_reference, status, created_at")
      .order("created_at", { ascending: false })
      .limit(25),
    supabase
      .from("withdrawals")
      .select("id, user_id, amount, currency, destination, status, created_at")
      .order("created_at", { ascending: false })
      .limit(25),
    supabase
      .from("users")
      .select("id, username, email, status, created_at, role:roles(name), wallet:wallets(balance, currency)")
      .order("created_at", { ascending: false })
      .limit(100),
    supabase.from("competitions").select("id, name, slug").eq("is_active", true).order("tier", { ascending: true }),
    supabase.from("audit_logs").select("id, action, entity_type, entity_id, created_at").order("created_at", { ascending: false }).limit(25),
  ]);

  const userMap = new Map(
    (usersRes.data || []).map((u) => [u.id, { username: u.username, email: u.email }])
  );

  const deposits = (depositsRes.data || []).map((d) => ({
    ...d,
    user: userMap.get(d.user_id) || { username: "unknown", email: "" },
  }));

  const withdrawals = (withdrawalsRes.data || []).map((w) => ({
    ...w,
    user: userMap.get(w.user_id) || { username: "unknown", email: "" },
  }));

  return (
    <AdminDashboardClient
      metrics={{
        totalUsers: totalUsersRes.count ?? 0,
        activeUsers: activeUsersRes.count ?? 0,
        pendingDeposits: pendingDepositsRes.count ?? 0,
        totalTransactions: totalTxRes.count ?? 0,
        upcomingFixtures: upcomingFixRes.count ?? 0,
        activeMarkets: openMarketsRes.count ?? 0,
      }}
      deposits={deposits as never}
      withdrawals={withdrawals as never}
      users={(usersRes.data as never) || []}
      competitions={compsRes.data || []}
      auditLogs={auditRes.data || []}
    />
  );
}