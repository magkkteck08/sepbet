import { redirect } from "next/navigation";
import { getCurrentUser } from "@/modules/authentication/service";
import { getUserDashboardData } from "@/modules/wallet/service";
import { DashboardClient } from "@/components/wallet/DashboardClient";

export default async function DashboardPage() {
  const user = await getCurrentUser();
  if (!user) {
    redirect("/login");
  }

  // Automatically route admins to the Admin Control Panel
  if (user.role === "super_admin" || user.role === "admin") {
    redirect("/admin");
  }

  const data = await getUserDashboardData(user.id);

  return (
    <DashboardClient
      user={{ username: user.username, email: user.email, role: user.role }}
      wallet={{
        balance: Number(data.wallet.balance),
        currency: data.wallet.currency,
      }}
      btcDepositAddress={data.btcDepositAddress}
      bets={data.bets as never}
      savedSlips={data.savedSlips as never}
      deposits={data.deposits as never}
      withdrawals={data.withdrawals as never}
      transactions={data.transactions as never}
    />
  );
}