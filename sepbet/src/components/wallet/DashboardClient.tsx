"use client";

import { useState, useEffect } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { ArrowLeft, Wallet, ArrowDownLeft, ArrowUpRight, Ticket, Receipt } from "lucide-react";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Badge } from "@/components/ui/badge";
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@/components/ui/tabs";

interface LegItem {
  id: string;
  odds_at_selection: number;
  selection: { code: string; label: string; odds?: { decimal_odds: number } | { decimal_odds: number }[] | null } | { code: string; label: string; odds?: { decimal_odds: number } | { decimal_odds: number }[] | null }[] | null;
  fixture: {
    id: string;
    status: string;
    kickoff_at?: string | null;
    live_minute?: number | null;
    live_home_score?: number | null;
    live_away_score?: number | null;
    home_team: { name: string } | { name: string }[] | null;
    away_team: { name: string } | { name: string }[] | null;
    match_results?: { home_score: number; away_score: number } | { home_score: number; away_score: number }[] | null;
  } | null;
}

interface Props {
  user: { username: string; email: string; role: string };
  wallet: { balance: number; currency: string };
  btcDepositAddress: string;
  bets: Array<{
    id: string;
    stake: number;
    combined_odds: number;
    potential_return: number;
    status: string;
    created_at: string;
    bet_slip:
      | { bet_code: string; bet_selections?: LegItem[] }
      | { bet_code: string; bet_selections?: LegItem[] }[]
      | null;
  }>;
  savedSlips: Array<{
    id: string;
    bet_code: string;
    stake: number;
    combined_odds: number;
    potential_return: number;
    created_at: string;
  }>;
  deposits: Array<{
    id: string;
    amount: number;
    currency: string;
    method: string;
    tx_reference: string | null;
    status: string;
    review_note: string | null;
    created_at: string;
  }>;
  withdrawals: Array<{
    id: string;
    amount: number;
    currency: string;
    destination: string;
    status: string;
    review_note: string | null;
    created_at: string;
  }>;
  transactions: Array<{
    id: string;
    amount: number;
    currency: string;
    transaction_type: string;
    payment_method: string | null;
    status: string;
    reference_id: string | null;
    created_at: string;
  }>;
}

function formatKickoff(iso?: string | null) {
  if (!iso) return "Scheduled";
  return new Date(iso).toLocaleString(undefined, {
    month: "short",
    day: "numeric",
    hour: "2-digit",
    minute: "2-digit",
  });
}

function statusBadge(status: string) {
  const styles: Record<string, string> = {
    approved: "bg-emerald-500/15 text-emerald-400 border-emerald-500/30",
    won: "bg-emerald-500/15 text-emerald-400 border-emerald-500/30",
    pending: "bg-amber-500/15 text-amber-400 border-amber-500/30",
    processing: "bg-sky-500/15 text-sky-400 border-sky-500/30",
    rejected: "bg-red-500/15 text-red-400 border-red-500/30",
    lost: "bg-red-500/15 text-red-400 border-red-500/30",
    cashed_out: "bg-sky-500/15 text-sky-400 border-sky-500/30",
  };
  return (
    <Badge variant="outline" className={`text-[11px] uppercase ${styles[status] || ""}`}>
      {status}
    </Badge>
  );
}

export function DashboardClient({
  user,
  wallet,
  btcDepositAddress,
  bets,
  savedSlips,
  deposits,
  withdrawals,
  transactions,
}: Props) {
  const router = useRouter();
  const [depMethod, setDepMethod] = useState<"bitcoin" | "manual">("bitcoin");
  const [depAmount, setDepAmount] = useState("100");
  const [depRef, setDepRef] = useState("");
  const [depProof, setDepProof] = useState("");

  const [wdAmount, setWdAmount] = useState("");
  const [wdDest, setWdDest] = useState("");

  const [betFilter, setBetFilter] = useState<"active" | "settled" | "all">("active");
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState<{ type: "ok" | "err"; text: string } | null>(null);

  const activeBets = bets.filter((b) => b.status === "pending");
  const settledBets = bets.filter((b) => b.status !== "pending");
  const visibleBets =
    betFilter === "active" ? activeBets : betFilter === "settled" ? settledBets : bets;

  // Auto-refresh every 10s so live scores, minutes, and settlements sync automatically
  useEffect(() => {
    const timer = setInterval(() => {
      router.refresh();
    }, 10000);
    return () => clearInterval(timer);
  }, [router]);

  async function handleCashout(betId: string) {
    setBusy(true);
    setMessage(null);
    try {
      const res = await fetch(`/api/bets/${betId}/cashout`, { method: "POST" });
      const data = await res.json();
      if (!res.ok) {
        setMessage({ type: "err", text: data.error || "Cash-out unavailable" });
        return;
      }
      setMessage({
        type: "ok",
        text: `Cashed out ${wallet.currency} ${Number(data.cashout.cashed_out).toFixed(2)}! New balance: ${wallet.currency} ${Number(data.cashout.new_balance).toFixed(2)}.`,
      });
      router.refresh();
    } finally {
      setBusy(false);
    }
  }

  function estimateCashout(potentialReturn: number, legs: LegItem[]): number | null {
    if (legs.length === 0) return null;
    let combinedLive = 1;
    for (const leg of legs) {
      if (leg.fixture?.status === "finished") {
        combinedLive *= 1;
      } else {
        const sel = leg.selection ? (Array.isArray(leg.selection) ? leg.selection[0] : leg.selection) : null;
        const oddObj = sel?.odds ? (Array.isArray(sel.odds) ? sel.odds[0] : sel.odds) : null;
        const liveOdd = Number(oddObj?.decimal_odds || leg.odds_at_selection);
        if (!liveOdd || liveOdd <= 1) return null;
        combinedLive *= liveOdd;
      }
    }
    const val = (potentialReturn / combinedLive) * 0.95;
    return Number(Math.max(0.01, Math.min(potentialReturn * 0.98, val)).toFixed(2));
  }

  async function submitDeposit(e: React.FormEvent) {
    e.preventDefault();
    setBusy(true);
    setMessage(null);
    try {
      const res = await fetch("/api/wallet/deposit", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          amount: Number(depAmount),
          method: depMethod,
          txReference: depRef,
          proofUrl: depProof,
        }),
      });
      const data = await res.json();
      if (!res.ok) {
        setMessage({ type: "err", text: data.error || "Deposit submission failed" });
        return;
      }
      setDepRef("");
      setDepProof("");
      setMessage({
        type: "ok",
        text: "Deposit request submitted (Pending Admin Verification). Funds are credited only after admin approval.",
      });
      router.refresh();
    } finally {
      setBusy(false);
    }
  }

  async function submitWithdrawal(e: React.FormEvent) {
    e.preventDefault();
    setBusy(true);
    setMessage(null);
    try {
      const res = await fetch("/api/wallet/withdraw", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          amount: Number(wdAmount),
          destination: wdDest,
        }),
      });
      const data = await res.json();
      if (!res.ok) {
        setMessage({ type: "err", text: data.error || "Withdrawal failed" });
        return;
      }
      setWdAmount("");
      setWdDest("");
      setMessage({ type: "ok", text: "Withdrawal request submitted for admin processing." });
      router.refresh();
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="min-h-screen bg-background text-foreground p-4 md:p-6">
      <div className="max-w-6xl mx-auto space-y-6">
        <div className="flex flex-wrap items-center justify-between gap-4">
          <div className="flex items-center gap-3">
            <Link href="/">
              <Button variant="outline" size="sm" className="gap-1.5">
                <ArrowLeft className="h-4 w-4" />
                Sportsbook
              </Button>
            </Link>
            <div>
              <h1 className="text-xl font-bold">Account & Wallet</h1>
              <p className="text-xs text-muted-foreground">
                @{user.username} · {user.email}
              </p>
            </div>
          </div>

          <Card className="border-primary/30 bg-card px-5 py-3 flex items-center gap-3">
            <Wallet className="h-5 w-5 text-primary" />
            <div>
              <div className="text-[11px] uppercase text-muted-foreground">Available Balance</div>
              <div className="text-xl font-bold text-primary">
                {wallet.currency} {Number(wallet.balance).toFixed(2)}
              </div>
            </div>
          </Card>
        </div>

        {message && (
          <div
            className={`rounded-md border px-4 py-3 text-sm ${
              message.type === "ok"
                ? "bg-primary/15 border-primary/30 text-primary"
                : "bg-destructive/15 border-destructive/30 text-red-400"
            }`}
          >
            {message.text}
          </div>
        )}

        <Tabs defaultValue="wallet" className="space-y-4">
          <TabsList className="bg-card border border-border">
            <TabsTrigger value="wallet">Deposit & Withdraw</TabsTrigger>
            <TabsTrigger value="bets">My Bets ({activeBets.length})</TabsTrigger>
            <TabsTrigger value="slips">Saved Slips ({savedSlips.length})</TabsTrigger>
            <TabsTrigger value="ledger">Ledger ({transactions.length})</TabsTrigger>
          </TabsList>

          <TabsContent value="wallet" className="space-y-4">
            <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
              <Card className="bg-card border-border">
                <CardHeader>
                  <CardTitle className="text-base flex items-center gap-2">
                    <ArrowDownLeft className="h-4 w-4 text-primary" />
                    Submit Deposit
                  </CardTitle>
                  <CardDescription>
                    Deposits require admin verification before crediting your wallet.
                  </CardDescription>
                </CardHeader>
                <CardContent>
                  <form onSubmit={submitDeposit} className="space-y-3">
                    <div className="flex gap-2">
                      <Button
                        type="button"
                        size="sm"
                        variant={depMethod === "bitcoin" ? "default" : "secondary"}
                        onClick={() => setDepMethod("bitcoin")}
                      >
                        Bitcoin (BTC)
                      </Button>
                      <Button
                        type="button"
                        size="sm"
                        variant={depMethod === "manual" ? "default" : "secondary"}
                        onClick={() => setDepMethod("manual")}
                      >
                        Manual Transfer
                      </Button>
                    </div>

                    {depMethod === "bitcoin" && (
                      <div className="rounded-md bg-background border border-border p-3 text-xs space-y-1">
                        <div className="text-muted-foreground">Assigned BTC Deposit Address:</div>
                        <div className="font-mono text-primary break-all select-all">
                          {btcDepositAddress}
                        </div>
                      </div>
                    )}

                    <div className="space-y-1">
                      <Label>Amount ({wallet.currency})</Label>
                      <Input
                        type="number"
                        min="1"
                        step="0.01"
                        value={depAmount}
                        onChange={(e) => setDepAmount(e.target.value)}
                        required
                      />
                    </div>
                    <div className="space-y-1">
                      <Label>
                        {depMethod === "bitcoin" ? "BTC Transaction Hash / Reference" : "Bank / Transfer Reference"}
                      </Label>
                      <Input
                        value={depRef}
                        onChange={(e) => setDepRef(e.target.value)}
                        placeholder="e.g. TX-98234100"
                        required
                      />
                    </div>
                    {depMethod === "manual" && (
                      <div className="space-y-1">
                        <Label>Payment Evidence URL (optional)</Label>
                        <Input
                          type="url"
                          value={depProof}
                          onChange={(e) => setDepProof(e.target.value)}
                          placeholder="https://..."
                        />
                      </div>
                    )}
                    <Button type="submit" className="w-full" disabled={busy}>
                      {busy ? "Submitting..." : "Submit Deposit Request"}
                    </Button>
                  </form>
                </CardContent>
              </Card>

              <Card className="bg-card border-border">
                <CardHeader>
                  <CardTitle className="text-base flex items-center gap-2">
                    <ArrowUpRight className="h-4 w-4 text-accent" />
                    Request Withdrawal
                  </CardTitle>
                  <CardDescription>
                    Funds are reserved immediately and released after admin review.
                  </CardDescription>
                </CardHeader>
                <CardContent>
                  <form onSubmit={submitWithdrawal} className="space-y-3">
                    <div className="space-y-1">
                      <Label>Amount ({wallet.currency})</Label>
                      <Input
                        type="number"
                        min="1"
                        step="0.01"
                        value={wdAmount}
                        onChange={(e) => setWdAmount(e.target.value)}
                        placeholder="50.00"
                        required
                      />
                    </div>
                    <div className="space-y-1">
                      <Label>Destination (BTC Address or Bank Account)</Label>
                      <Input
                        value={wdDest}
                        onChange={(e) => setWdDest(e.target.value)}
                        placeholder="bc1q... or Bank / Account No."
                        required
                      />
                    </div>
                    <Button type="submit" variant="secondary" className="w-full" disabled={busy}>
                      {busy ? "Submitting..." : "Submit Withdrawal Request"}
                    </Button>
                  </form>
                </CardContent>
              </Card>
            </div>

            <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
              <Card className="bg-card border-border">
                <CardHeader>
                  <CardTitle className="text-sm">Recent Deposits</CardTitle>
                </CardHeader>
                <CardContent className="space-y-2 text-xs">
                  {deposits.length === 0 ? (
                    <p className="text-muted-foreground">No deposits yet.</p>
                  ) : (
                    deposits.map((d) => (
                      <div key={d.id} className="flex items-center justify-between border-b border-border pb-2">
                        <div>
                          <div className="font-semibold">
                            {d.currency} {Number(d.amount).toFixed(2)} ({d.method.toUpperCase()})
                          </div>
                          <div className="text-muted-foreground">{d.tx_reference}</div>
                        </div>
                        {statusBadge(d.status)}
                      </div>
                    ))
                  )}
                </CardContent>
              </Card>

              <Card className="bg-card border-border">
                <CardHeader>
                  <CardTitle className="text-sm">Recent Withdrawals</CardTitle>
                </CardHeader>
                <CardContent className="space-y-2 text-xs">
                  {withdrawals.length === 0 ? (
                    <p className="text-muted-foreground">No withdrawals yet.</p>
                  ) : (
                    withdrawals.map((w) => (
                      <div key={w.id} className="flex items-center justify-between border-b border-border pb-2">
                        <div>
                          <div className="font-semibold">
                            {w.currency} {Number(w.amount).toFixed(2)}
                          </div>
                          <div className="text-muted-foreground truncate max-w-[200px]">{w.destination}</div>
                        </div>
                        {statusBadge(w.status)}
                      </div>
                    ))
                  )}
                </CardContent>
              </Card>
            </div>
          </TabsContent>

          <TabsContent value="bets">
            <Card className="bg-card border-border">
              <CardHeader className="flex flex-row flex-wrap items-center justify-between gap-2">
                <CardTitle className="text-base flex items-center gap-2">
                  <Ticket className="h-4 w-4 text-primary" />
                  Betting History & Live Match Tracker
                </CardTitle>
                <div className="flex gap-1.5">
                  <Button
                    size="sm"
                    variant={betFilter === "active" ? "default" : "secondary"}
                    className="h-7 text-xs"
                    onClick={() => setBetFilter("active")}
                  >
                    Active ({activeBets.length})
                  </Button>
                  <Button
                    size="sm"
                    variant={betFilter === "settled" ? "default" : "secondary"}
                    className="h-7 text-xs"
                    onClick={() => setBetFilter("settled")}
                  >
                    Settled ({settledBets.length})
                  </Button>
                  <Button
                    size="sm"
                    variant={betFilter === "all" ? "default" : "secondary"}
                    className="h-7 text-xs"
                    onClick={() => setBetFilter("all")}
                  >
                    All ({bets.length})
                  </Button>
                </div>
              </CardHeader>
              <CardContent className="space-y-3 text-xs">
                {visibleBets.length === 0 ? (
                  <p className="text-muted-foreground">No tickets in this view.</p>
                ) : (
                  visibleBets.map((b) => {
                    const slip = Array.isArray(b.bet_slip) ? b.bet_slip[0] : b.bet_slip;
                    const legs = slip?.bet_selections || [];
                    return (
                      <div key={b.id} className="rounded-md border border-border bg-background p-3 space-y-2">
                        <div className="flex flex-wrap items-center justify-between gap-2">
                          <div>
                            <span className="font-mono font-bold text-primary">{slip?.bet_code || "BET"}</span>{" "}
                            <span className="text-muted-foreground">
                              · Stake: {wallet.currency} {Number(b.stake).toFixed(2)} · Odds: {Number(b.combined_odds).toFixed(2)}
                            </span>
                          </div>
                          <div className="flex items-center gap-2">
                            <span className="font-semibold">
                              Return: {wallet.currency} {Number(b.potential_return).toFixed(2)}
                            </span>
                            {b.status === "pending" && (() => {
                              const coVal = estimateCashout(Number(b.potential_return), legs);
                              return coVal ? (
                                <Button
                                  size="sm"
                                  className="h-7 text-xs bg-emerald-600 hover:bg-emerald-500 text-white"
                                  disabled={busy}
                                  onClick={() => handleCashout(b.id)}
                                >
                                  Cash Out {wallet.currency} {coVal.toFixed(2)}
                                </Button>
                              ) : null;
                            })()}
                            {statusBadge(b.status)}
                          </div>
                        </div>

                        {legs.length > 0 && (
                          <div className="space-y-1.5 pt-1 border-t border-border/60">
                            {legs.map((leg) => {
                              const fix = leg.fixture;
                              const home = fix?.home_team
                                ? Array.isArray(fix.home_team)
                                  ? fix.home_team[0]?.name
                                  : fix.home_team.name
                                : "Home";
                              const away = fix?.away_team
                                ? Array.isArray(fix.away_team)
                                  ? fix.away_team[0]?.name
                                  : fix.away_team.name
                                : "Away";
                              const sel = leg.selection
                                ? Array.isArray(leg.selection)
                                  ? leg.selection[0]
                                  : leg.selection
                                : null;
                              const ft = fix?.match_results
                                ? Array.isArray(fix.match_results)
                                  ? fix.match_results[0]
                                  : fix.match_results
                                : null;

                              let scoreTag = formatKickoff(fix?.kickoff_at);
                              if (fix?.status === "live") {
                                scoreTag = `LIVE ${fix.live_minute ?? 1}' · ${fix.live_home_score ?? 0} - ${fix.live_away_score ?? 0}`;
                              } else if (fix?.status === "finished" && ft) {
                                scoreTag = `FT · ${ft.home_score} - ${ft.away_score}`;
                              }

                              return (
                                <div key={leg.id} className="flex flex-wrap items-center justify-between gap-2 text-[11px] text-muted-foreground">
                                  <span>
                                    <strong className="text-foreground">{home} vs {away}</strong> — Pick: <span className="text-primary font-semibold">{sel?.label || sel?.code}</span> (@{Number(leg.odds_at_selection).toFixed(2)})
                                  </span>
                                  <span className={fix?.status === "live" ? "font-mono font-bold text-red-400" : "font-mono"}>
                                    {scoreTag}
                                  </span>
                                </div>
                              );
                            })}
                          </div>
                        )}
                      </div>
                    );
                  })
                )}
              </CardContent>
            </Card>
          </TabsContent>

          <TabsContent value="slips">
            <Card className="bg-card border-border">
              <CardHeader>
                <CardTitle className="text-base">Saved Bet Slips</CardTitle>
              </CardHeader>
              <CardContent className="space-y-2 text-xs">
                {savedSlips.length === 0 ? (
                  <p className="text-muted-foreground">No saved bet slips yet.</p>
                ) : (
                  savedSlips.map((s) => (
                    <div key={s.id} className="flex items-center justify-between border-b border-border pb-2">
                      <div>
                        <div className="font-mono font-bold text-accent">{s.bet_code}</div>
                        <div className="text-muted-foreground">
                          Combined Odds: {Number(s.combined_odds).toFixed(2)} · Potential Return: {wallet.currency} {Number(s.potential_return).toFixed(2)}
                        </div>
                      </div>
                      <Badge variant="secondary">SAVED</Badge>
                    </div>
                  ))
                )}
              </CardContent>
            </Card>
          </TabsContent>

          <TabsContent value="ledger">
            <Card className="bg-card border-border">
              <CardHeader>
                <CardTitle className="text-base flex items-center gap-2">
                  <Receipt className="h-4 w-4 text-primary" />
                  Transaction Ledger
                </CardTitle>
              </CardHeader>
              <CardContent className="space-y-2 text-xs">
                {transactions.length === 0 ? (
                  <p className="text-muted-foreground">No ledger entries yet.</p>
                ) : (
                  transactions.map((t) => (
                    <div key={t.id} className="flex items-center justify-between border-b border-border pb-2">
                      <div>
                        <div className="font-semibold uppercase">{t.transaction_type.replace("_", " ")}</div>
                        <div className="text-muted-foreground">
                          {t.reference_id || t.payment_method || "wallet"} · {new Date(t.created_at).toLocaleString()}
                        </div>
                      </div>
                      <div className="text-right space-y-1">
                        <div className={`font-bold ${Number(t.amount) >= 0 ? "text-emerald-400" : "text-red-400"}`}>
                          {Number(t.amount) >= 0 ? "+" : ""}
                          {t.currency} {Number(t.amount).toFixed(2)}
                        </div>
                        {statusBadge(t.status)}
                      </div>
                    </div>
                  ))
                )}
              </CardContent>
            </Card>
          </TabsContent>
        </Tabs>
      </div>
    </div>
  );
}