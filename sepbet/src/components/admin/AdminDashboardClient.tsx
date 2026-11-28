"use client";

import { useState } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import {
  ArrowLeft,
  Users,
  Wallet,
  Activity,
  Calendar,
  RefreshCw,
  CheckCircle2,
  XCircle,
  Search,
} from "lucide-react";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Badge } from "@/components/ui/badge";

interface Props {
  metrics: {
    totalUsers: number;
    activeUsers: number;
    pendingDeposits: number;
    totalTransactions: number;
    upcomingFixtures: number;
    activeMarkets: number;
  };
  deposits: Array<{
    id: string;
    amount: number;
    currency: string;
    method: string;
    tx_reference: string | null;
    status: string;
    created_at: string;
    user: { username: string; email: string } | { username: string; email: string }[] | null;
  }>;
  withdrawals: Array<{
    id: string;
    amount: number;
    currency: string;
    destination: string;
    status: string;
    created_at: string;
    user: { username: string; email: string } | { username: string; email: string }[] | null;
  }>;
  users: Array<{
    id: string;
    username: string;
    email: string;
    status: string;
    created_at: string;
    role: { name: string } | { name: string }[] | null;
    wallet: { balance: number; currency: string } | { balance: number; currency: string }[] | null;
  }>;
  competitions: Array<{ id: string; name: string; slug: string }>;
  auditLogs: Array<{
    id: string;
    action: string;
    entity_type: string;
    entity_id: string | null;
    created_at: string;
  }>;
}

export function AdminDashboardClient({
  metrics,
  deposits,
  withdrawals,
  users,
  competitions,
  auditLogs,
}: Props) {
  const router = useRouter();
  const [tab, setTab] = useState<"finance" | "users" | "fixtures" | "odds">("finance");
  const [busy, setBusy] = useState(false);
  const [notice, setNotice] = useState<{ type: "ok" | "err"; text: string } | null>(null);

  // User search
  const [userSearch, setUserSearch] = useState("");

  // Manual fixture form
  const [compId, setCompId] = useState(competitions[0]?.id || "");
  const [homeTeam, setHomeTeam] = useState("");
  const [awayTeam, setAwayTeam] = useState("");
  const [kickoff, setKickoff] = useState(() => {
    const d = new Date(Date.now() + 2 * 60 * 60 * 1000);
    return d.toISOString().slice(0, 16);
  });

  // SmartOdds margin
  const [margin, setMargin] = useState("0.06");

  // Bet code lookup
  const [betCode, setBetCode] = useState("");
  const [betCodeResult, setBetCodeResult] = useState<string | null>(null);

  async function processDeposit(id: string, action: "approve" | "reject") {
    setBusy(true);
    setNotice(null);
    try {
      const res = await fetch(`/api/admin/deposits/${id}`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ action }),
      });
      const data = await res.json();
      if (!res.ok) {
        setNotice({ type: "err", text: data.error || "Action failed" });
        return;
      }
      setNotice({ type: "ok", text: `Deposit ${action}d successfully.` });
      router.refresh();
    } finally {
      setBusy(false);
    }
  }

  async function processWithdrawal(id: string, action: "approve" | "reject") {
    setBusy(true);
    setNotice(null);
    try {
      const res = await fetch(`/api/admin/withdrawals/${id}`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ action }),
      });
      const data = await res.json();
      if (!res.ok) {
        setNotice({ type: "err", text: data.error || "Action failed" });
        return;
      }
      setNotice({ type: "ok", text: `Withdrawal ${action}d successfully.` });
      router.refresh();
    } finally {
      setBusy(false);
    }
  }

  async function toggleUserStatus(id: string, currentStatus: string) {
    setBusy(true);
    setNotice(null);
    const nextStatus = currentStatus === "active" ? "suspended" : "active";
    try {
      const res = await fetch(`/api/admin/users/${id}`, {
        method: "PATCH",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ status: nextStatus }),
      });
      const data = await res.json();
      if (!res.ok) {
        setNotice({ type: "err", text: data.error || "Failed to update user" });
        return;
      }
      setNotice({ type: "ok", text: `User status set to ${nextStatus}.` });
      router.refresh();
    } finally {
      setBusy(false);
    }
  }

  async function createFixture(e: React.FormEvent) {
    e.preventDefault();
    setBusy(true);
    setNotice(null);
    try {
      const res = await fetch("/api/admin/fixtures", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          competitionId: compId,
          homeTeamName: homeTeam,
          awayTeamName: awayTeam,
          kickoffAt: new Date(kickoff).toISOString(),
        }),
      });
      const data = await res.json();
      if (!res.ok) {
        setNotice({ type: "err", text: data.error || "Failed to create fixture" });
        return;
      }
      setHomeTeam("");
      setAwayTeam("");
      setNotice({ type: "ok", text: "Manual fixture created. Run SmartOdds Recalculate to price it." });
      router.refresh();
    } finally {
      setBusy(false);
    }
  }

  async function runSmartOdds() {
    setBusy(true);
    setNotice(null);
    try {
      const res = await fetch("/api/admin/odds/recalculate", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ margin: Number(margin) || 0.06, limit: 120 }),
      });
      const data = await res.json();
      if (!res.ok) {
        setNotice({ type: "err", text: data.error || "SmartOdds failed" });
        return;
      }
      setNotice({
        type: "ok",
        text: `SmartOdds complete: ${data.odds.fixturesPriced} fixtures priced, ${data.odds.oddsUpdated} odds updated (margin ${(data.odds.margin * 100).toFixed(1)}%).`,
      });
      router.refresh();
    } finally {
      setBusy(false);
    }
  }

  async function lookupBetCode(e: React.FormEvent) {
    e.preventDefault();
    if (!betCode.trim()) return;
    const res = await fetch(`/api/betslips/${encodeURIComponent(betCode.trim())}`);
    const data = await res.json();
    if (!res.ok) {
      setBetCodeResult(`Error: ${data.error || "Not found"}`);
    } else {
      setBetCodeResult(
        `${data.slip.bet_code} · Status: ${data.slip.status.toUpperCase()} · Odds: ${data.slip.combined_odds} · Stake: ${data.slip.stake} · Selections: ${data.slip.bet_selections?.length || 0}`
      );
    }
  }

  const filteredUsers = users.filter(
    (u) =>
      u.username.toLowerCase().includes(userSearch.toLowerCase()) ||
      u.email.toLowerCase().includes(userSearch.toLowerCase())
  );

  return (
    <div className="min-h-screen bg-background text-foreground p-4 md:p-6">
      <div className="max-w-7xl mx-auto space-y-6">
        {/* Header */}
        <div className="flex flex-wrap items-center justify-between gap-4">
          <div className="flex items-center gap-3">
            <Link href="/">
              <Button variant="outline" size="sm" className="gap-1.5">
                <ArrowLeft className="h-4 w-4" />
                Sportsbook
              </Button>
            </Link>
            <div>
              <h1 className="text-xl font-bold">Admin Control Panel</h1>
              <p className="text-xs text-muted-foreground">
                Platform oversight, payments, users, fixtures & SmartOdds Engine
              </p>
            </div>
          </div>
          <Badge variant="outline" className="border-primary/40 text-primary">
            SmartOdds Engine: Active
          </Badge>
        </div>

        {/* Overview Cards */}
        <div className="grid grid-cols-2 md:grid-cols-3 lg:grid-cols-6 gap-3">
          {[
            { label: "Total Users", value: metrics.totalUsers, icon: Users },
            { label: "Active Users", value: metrics.activeUsers, icon: Users },
            { label: "Pending Deposits", value: metrics.pendingDeposits, icon: Wallet },
            { label: "Transactions", value: metrics.totalTransactions, icon: Activity },
            { label: "Upcoming Fixtures", value: metrics.upcomingFixtures, icon: Calendar },
            { label: "Open Markets", value: metrics.activeMarkets, icon: Activity },
          ].map((m) => (
            <Card key={m.label} className="bg-card border-border">
              <CardContent className="p-4">
                <div className="text-[11px] text-muted-foreground">{m.label}</div>
                <div className="text-2xl font-bold mt-1">{m.value}</div>
              </CardContent>
            </Card>
          ))}
        </div>

        {notice && (
          <div
            className={`rounded-md border px-4 py-3 text-sm ${
              notice.type === "ok"
                ? "bg-primary/15 border-primary/30 text-primary"
                : "bg-destructive/15 border-destructive/30 text-red-400"
            }`}
          >
            {notice.text}
          </div>
        )}

        {/* Section Switcher */}
        <div className="flex flex-wrap gap-2 border-b border-border pb-3">
          {[
            { key: "finance", label: `Finance & Payments (${metrics.pendingDeposits} pending)` },
            { key: "users", label: `Users (${users.length})` },
            { key: "fixtures", label: "Manual Fixtures & Bet Codes" },
            { key: "odds", label: "SmartOdds & Audit Logs" },
          ].map((t) => (
            <Button
              key={t.key}
              size="sm"
              variant={tab === t.key ? "default" : "secondary"}
              onClick={() => setTab(t.key as typeof tab)}
            >
              {t.label}
            </Button>
          ))}
        </div>

        {/* FINANCE TAB */}
        {tab === "finance" && (
          <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
            <Card className="bg-card border-border">
              <CardHeader>
                <CardTitle className="text-base">Deposit Requests</CardTitle>
                <CardDescription>Approve to credit wallet atomically or reject.</CardDescription>
              </CardHeader>
              <CardContent className="space-y-3 text-xs">
                {deposits.length === 0 ? (
                  <p className="text-muted-foreground">No deposits yet.</p>
                ) : (
                  deposits.map((d) => {
                    const u = Array.isArray(d.user) ? d.user[0] : d.user;
                    return (
                      <div key={d.id} className="rounded-md border border-border bg-background p-3 space-y-2">
                        <div className="flex items-center justify-between">
                          <div>
                            <span className="font-bold text-sm">
                              {d.currency} {Number(d.amount).toFixed(2)}
                            </span>{" "}
                            <span className="text-muted-foreground">
                              by @{u?.username || "user"} ({d.method.toUpperCase()})
                            </span>
                          </div>
                          <Badge variant="outline" className="uppercase text-[10px]">{d.status}</Badge>
                        </div>
                        <div className="text-muted-foreground">Ref: {d.tx_reference || "-"}</div>
                        {d.status === "pending" && (
                          <div className="flex gap-2 pt-1">
                            <Button
                              size="sm"
                              className="h-7 text-xs gap-1"
                              disabled={busy}
                              onClick={() => processDeposit(d.id, "approve")}
                            >
                              <CheckCircle2 className="h-3.5 w-3.5" /> Approve
                            </Button>
                            <Button
                              size="sm"
                              variant="destructive"
                              className="h-7 text-xs gap-1"
                              disabled={busy}
                              onClick={() => processDeposit(d.id, "reject")}
                            >
                              <XCircle className="h-3.5 w-3.5" /> Reject
                            </Button>
                          </div>
                        )}
                      </div>
                    );
                  })
                )}
              </CardContent>
            </Card>

            <Card className="bg-card border-border">
              <CardHeader>
                <CardTitle className="text-base">Withdrawal Requests</CardTitle>
                <CardDescription>Rejecting refunds the held amount back to the user.</CardDescription>
              </CardHeader>
              <CardContent className="space-y-3 text-xs">
                {withdrawals.length === 0 ? (
                  <p className="text-muted-foreground">No withdrawals yet.</p>
                ) : (
                  withdrawals.map((w) => {
                    const u = Array.isArray(w.user) ? w.user[0] : w.user;
                    return (
                      <div key={w.id} className="rounded-md border border-border bg-background p-3 space-y-2">
                        <div className="flex items-center justify-between">
                          <div>
                            <span className="font-bold text-sm">
                              {w.currency} {Number(w.amount).toFixed(2)}
                            </span>{" "}
                            <span className="text-muted-foreground">by @{u?.username || "user"}</span>
                          </div>
                          <Badge variant="outline" className="uppercase text-[10px]">{w.status}</Badge>
                        </div>
                        <div className="text-muted-foreground break-all">To: {w.destination}</div>
                        {w.status === "pending" && (
                          <div className="flex gap-2 pt-1">
                            <Button
                              size="sm"
                              className="h-7 text-xs"
                              disabled={busy}
                              onClick={() => processWithdrawal(w.id, "approve")}
                            >
                              Approve Payout
                            </Button>
                            <Button
                              size="sm"
                              variant="destructive"
                              className="h-7 text-xs"
                              disabled={busy}
                              onClick={() => processWithdrawal(w.id, "reject")}
                            >
                              Reject & Refund
                            </Button>
                          </div>
                        )}
                      </div>
                    );
                  })
                )}
              </CardContent>
            </Card>
          </div>
        )}

        {/* USERS TAB */}
        {tab === "users" && (
          <Card className="bg-card border-border">
            <CardHeader className="flex flex-row items-center justify-between gap-4">
              <CardTitle className="text-base">Registered Users</CardTitle>
              <div className="relative w-64">
                <Search className="h-4 w-4 text-muted-foreground absolute left-2.5 top-1/2 -translate-y-1/2" />
                <Input
                  value={userSearch}
                  onChange={(e) => setUserSearch(e.target.value)}
                  placeholder="Search username or email..."
                  className="pl-8 h-8 text-xs"
                />
              </div>
            </CardHeader>
            <CardContent className="space-y-2 text-xs">
              {filteredUsers.map((u) => {
                const role = Array.isArray(u.role) ? u.role[0] : u.role;
                const wallet = Array.isArray(u.wallet) ? u.wallet[0] : u.wallet;
                return (
                  <div
                    key={u.id}
                    className="flex flex-wrap items-center justify-between gap-2 border-b border-border pb-2.5"
                  >
                    <div>
                      <div className="font-semibold">
                        @{u.username}{" "}
                        <Badge variant="secondary" className="text-[10px] ml-1">
                          {role?.name || "customer"}
                        </Badge>
                      </div>
                      <div className="text-muted-foreground">{u.email}</div>
                    </div>
                    <div className="flex items-center gap-3">
                      <span className="font-mono font-semibold text-primary">
                        {wallet?.currency || "USD"} {Number(wallet?.balance || 0).toFixed(2)}
                      </span>
                      <Badge variant="outline" className="uppercase text-[10px]">
                        {u.status}
                      </Badge>
                      <Button
                        size="sm"
                        variant={u.status === "active" ? "destructive" : "default"}
                        className="h-7 text-xs"
                        disabled={busy}
                        onClick={() => toggleUserStatus(u.id, u.status)}
                      >
                        {u.status === "active" ? "Suspend" : "Activate"}
                      </Button>
                    </div>
                  </div>
                );
              })}
            </CardContent>
          </Card>
        )}

        {/* FIXTURES & BET CODE TAB */}
        {tab === "fixtures" && (
          <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
            <Card className="bg-card border-border">
              <CardHeader>
                <CardTitle className="text-base">Add Manual Fixture</CardTitle>
                <CardDescription>Create a scheduled match in any league.</CardDescription>
              </CardHeader>
              <CardContent>
                <form onSubmit={createFixture} className="space-y-3 text-xs">
                  <div className="space-y-1">
                    <Label>Competition</Label>
                    <select
                      value={compId}
                      onChange={(e) => setCompId(e.target.value)}
                      className="w-full h-9 rounded-md border border-border bg-background px-3 text-sm"
                    >
                      {competitions.map((c) => (
                        <option key={c.id} value={c.id}>
                          {c.name}
                        </option>
                      ))}
                    </select>
                  </div>
                  <div className="grid grid-cols-2 gap-2">
                    <div className="space-y-1">
                      <Label>Home Team</Label>
                      <Input value={homeTeam} onChange={(e) => setHomeTeam(e.target.value)} required />
                    </div>
                    <div className="space-y-1">
                      <Label>Away Team</Label>
                      <Input value={awayTeam} onChange={(e) => setAwayTeam(e.target.value)} required />
                    </div>
                  </div>
                  <div className="space-y-1">
                    <Label>Kickoff Time (Local)</Label>
                    <Input
                      type="datetime-local"
                      value={kickoff}
                      onChange={(e) => setKickoff(e.target.value)}
                      required
                    />
                  </div>
                  <Button type="submit" className="w-full" disabled={busy}>
                    Create Fixture
                  </Button>
                </form>
              </CardContent>
            </Card>

            <Card className="bg-card border-border">
              <CardHeader>
                <CardTitle className="text-base">Retrieve Bet Code</CardTitle>
                <CardDescription>Inspect any customer saved slip or placed bet.</CardDescription>
              </CardHeader>
              <CardContent className="space-y-3">
                <form onSubmit={lookupBetCode} className="flex gap-2">
                  <Input
                    value={betCode}
                    onChange={(e) => setBetCode(e.target.value)}
                    placeholder="SPT-12345678"
                    className="uppercase"
                  />
                  <Button type="submit">Lookup</Button>
                </form>
                {betCodeResult && (
                  <div className="rounded-md border border-border bg-background p-3 text-xs font-mono">
                    {betCodeResult}
                  </div>
                )}
              </CardContent>
            </Card>
          </div>
        )}

        {/* SMARTODDS & AUDIT TAB */}
        {tab === "odds" && (
          <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
            <Card className="bg-card border-border">
              <CardHeader>
                <CardTitle className="text-base">SmartOdds Engine Controls</CardTitle>
                <CardDescription>
                  Recalculate Elo ratings, Poisson probabilities, and update active markets.
                </CardDescription>
              </CardHeader>
              <CardContent className="space-y-3">
                <div className="space-y-1">
                  <Label>Bookmaker Margin (e.g. 0.06 = 6%)</Label>
                  <Input
                    type="number"
                    step="0.01"
                    min="0.01"
                    max="0.20"
                    value={margin}
                    onChange={(e) => setMargin(e.target.value)}
                  />
                </div>
                <Button onClick={runSmartOdds} disabled={busy} className="w-full gap-2">
                  <RefreshCw className={`h-4 w-4 ${busy ? "animate-spin" : ""}`} />
                  {busy ? "Running SmartOdds..." : "Recalculate Stats & Odds Now"}
                </Button>
              </CardContent>
            </Card>

            <Card className="bg-card border-border">
              <CardHeader>
                <CardTitle className="text-base">Recent Audit Logs</CardTitle>
              </CardHeader>
              <CardContent className="space-y-2 text-xs max-h-80 overflow-y-auto">
                {auditLogs.length === 0 ? (
                  <p className="text-muted-foreground">No audit events recorded yet.</p>
                ) : (
                  auditLogs.map((log) => (
                    <div key={log.id} className="flex items-center justify-between border-b border-border pb-2">
                      <div>
                        <span className="font-mono font-semibold text-primary">{log.action}</span>{" "}
                        <span className="text-muted-foreground">({log.entity_type})</span>
                      </div>
                      <span className="text-muted-foreground">
                        {new Date(log.created_at).toLocaleString()}
                      </span>
                    </div>
                  ))
                )}
              </CardContent>
            </Card>
          </div>
        )}
      </div>
    </div>
  );
}
