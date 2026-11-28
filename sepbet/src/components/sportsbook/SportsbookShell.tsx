"use client";

import { useState, useEffect, useCallback } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import {
  Search,
  ChevronDown,
  ChevronRight,
  Flame,
  Radio,
  Trophy,
  Wallet,
  Shield,
  LogOut,
  Trash2,
  Ticket,
  Copy,
  Check,
} from "lucide-react";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Badge } from "@/components/ui/badge";

export interface CountryNav {
  id: string;
  name: string;
  code: string;
  competitions: {
    id: string;
    name: string;
    slug: string;
    is_popular: boolean;
  }[];
}

export interface OddItem {
  decimal_odds: number;
}

export interface SelectionItem {
  id: string;
  code: string;
  label: string;
  odds: OddItem | OddItem[] | null;
}

export interface MarketItem {
  id: string;
  market_type: "match_result" | "double_chance" | "over_under" | "over_under_05" | "over_under_15" | "btts" | "one_up" | "team_totals" | "corners";
  line: number | null;
  status: string;
  selections: SelectionItem[];
}

export interface SportsbookFixture {
  id: string;
  kickoff_at: string;
  round: string | null;
  status: string;
  live_minute?: number | null;
  live_home_score?: number | null;
  live_away_score?: number | null;
  live_home_corners?: number | null;
  live_away_corners?: number | null;
  is_featured: boolean;
  competition: {
    id: string;
    name: string;
    slug: string;
    is_popular: boolean;
    country: { id: string; name: string; code: string } | null;
  };
  home_team: { id: string; name: string; short_name: string | null; logo_url: string | null };
  away_team: { id: string; name: string; short_name: string | null; logo_url: string | null };
  markets: MarketItem[];
}

export interface SlipPick {
  fixtureId: string;
  matchLabel: string;
  competitionName: string;
  marketId: string;
  marketLabel: string;
  selectionId: string;
  selectionCode: string;
  selectionLabel: string;
  odds: number;
}

interface Props {
  appName: string;
  countries: CountryNav[];
  initialFixtures: SportsbookFixture[];
  user: {
    id: string;
    username: string;
    role: "super_admin" | "admin" | "customer";
    balance: number;
    currency: string;
  } | null;
}

const MARKET_TABS = [
  { key: "match_result", label: "1X2" },
  { key: "double_chance", label: "Double Chance" },
  { key: "over_under_05", label: "O/U 0.5" },
  { key: "over_under_15", label: "O/U 1.5" },
  { key: "over_under", label: "O/U 2.5" },
  { key: "btts", label: "GG / NG" },
  { key: "one_up", label: "1UP" },
  { key: "team_totals", label: "Home / Away Ov" },
  { key: "corners", label: "Corners (8.5)" },
] as const;

const SELECTION_ORDER: Record<string, number> = {
  "1": 1,
  X: 2,
  "2": 3,
  "1X": 1,
  "12": 2,
  X2: 3,
  "O0.5": 1,
  "U0.5": 2,
  "O1.5": 1,
  "U1.5": 2,
  "O2.5": 1,
  "U2.5": 2,
  YES: 1,
  NO: 2,
  "1UP-H": 1,
  "1UP-A": 2,
  "HO0.5": 1,
  "HO1.5": 2,
  "AO0.5": 3,
  "AO1.5": 4,
  "CO8.5": 1,
  "CU8.5": 2,
};

function sortSelections(selections: SelectionItem[]): SelectionItem[] {
  return [...selections].sort(
    (a, b) => (SELECTION_ORDER[a.code] ?? 99) - (SELECTION_ORDER[b.code] ?? 99)
  );
}

function getDecimalOdds(sel: SelectionItem): number | null {
  if (!sel.odds) return null;
  const o = Array.isArray(sel.odds) ? sel.odds[0] : sel.odds;
  return o ? Number(o.decimal_odds) : null;
}

function teamInitials(name: string): string {
  return name
    .split(" ")
    .filter(Boolean)
    .slice(0, 2)
    .map((w) => w[0]?.toUpperCase() || "")
    .join("");
}

function formatKickoff(iso: string): string {
  const d = new Date(iso);
  return d.toLocaleString(undefined, {
    month: "short",
    day: "numeric",
    hour: "2-digit",
    minute: "2-digit",
  });
}

export function SportsbookShell({ appName, countries, initialFixtures, user }: Props) {
  const router = useRouter();
  const [fixtures, setFixtures] = useState<SportsbookFixture[]>(initialFixtures);
  const [loading, setLoading] = useState(false);
  const [balance, setBalance] = useState<number>(user?.balance ?? 0);

  const [activeView, setActiveView] = useState<"popular" | "live" | "competition">("popular");
  const [selectedSlug, setSelectedSlug] = useState<string | null>(null);
  const [expandedCountries, setExpandedCountries] = useState<Record<string, boolean>>({
    ENG: true,
    ESP: true,
  });
  const [searchQuery, setSearchQuery] = useState("");
  const [activeMarket, setActiveMarket] = useState<
    "match_result" | "double_chance" | "over_under" | "over_under_05" | "over_under_15" | "btts" | "one_up" | "team_totals" | "corners"
  >("match_result");

  const [picks, setPicks] = useState<SlipPick[]>([]);
  const [stake, setStake] = useState<string>("10");
  const [codeInput, setCodeInput] = useState("");
  const [slipLoading, setSlipLoading] = useState(false);
  const [slipError, setSlipError] = useState<string | null>(null);
  const [slipNotice, setSlipNotice] = useState<{ title: string; code?: string } | null>(null);
  const [copied, setCopied] = useState(false);
  const [mobileSlipOpen, setMobileSlipOpen] = useState(false);
  const [selectedFixtureId, setSelectedFixtureId] = useState<string | null>(null);
  const selectedFixture = fixtures.find((f) => f.id === selectedFixtureId) || null;

  const fetchFixtures = useCallback(
    async (
      opts: { view: "popular" | "live" | "competition"; slug?: string | null; q?: string },
      silent = false
    ) => {
      if (!silent) setLoading(true);
      const params = new URLSearchParams();
      if (opts.view === "popular") params.set("popular", "true");
      if (opts.view === "live") params.set("status", "live");
      if (opts.view === "competition" && opts.slug) params.set("competition", opts.slug);
      if (opts.q?.trim()) params.set("search", opts.q.trim());

      try {
        const res = await fetch(`/api/sportsbook?${params.toString()}`, { cache: "no-store" });
        const data = await res.json();
        if (Array.isArray(data.fixtures)) {
          setFixtures(data.fixtures);
        }
      } finally {
        if (!silent) setLoading(false);
      }
    },
    []
  );

  // Auto-poll every 5s so live scores, minutes, and in-play odds stay fresh
  useEffect(() => {
    const interval = setInterval(() => {
      fetchFixtures({ view: activeView, slug: selectedSlug, q: searchQuery }, true);
    }, 5000);
    return () => clearInterval(interval);
  }, [activeView, selectedSlug, searchQuery, fetchFixtures]);

  useEffect(() => {
    const timer = setTimeout(() => {
      if (searchQuery.trim().length > 0) {
        fetchFixtures({ view: activeView, slug: selectedSlug, q: searchQuery });
      }
    }, 300);
    return () => clearTimeout(timer);
  }, [searchQuery, activeView, selectedSlug, fetchFixtures]);

  function toggleCountry(code: string) {
    setExpandedCountries((prev) => ({ ...prev, [code]: !prev[code] }));
  }

  function handleSelectView(view: "popular" | "live") {
    setActiveView(view);
    setSelectedSlug(null);
    fetchFixtures({ view, q: searchQuery });
  }

  function handleSelectCompetition(slug: string) {
    setActiveView("competition");
    setSelectedSlug(slug);
    fetchFixtures({ view: "competition", slug, q: searchQuery });
  }

  function togglePick(fixture: SportsbookFixture, market: MarketItem, sel: SelectionItem) {
    const odds = getDecimalOdds(sel);
    if (!odds || market.status !== "open") return;
    setSlipError(null);
    setSlipNotice(null);

    setPicks((prev) => {
      const exists = prev.find((p) => p.selectionId === sel.id);
      if (exists) {
        return prev.filter((p) => p.selectionId !== sel.id);
      }
      const filtered = prev.filter((p) => p.fixtureId !== fixture.id);
      return [
        ...filtered,
        {
          fixtureId: fixture.id,
          matchLabel: `${fixture.home_team.name} vs ${fixture.away_team.name}`,
          competitionName: fixture.competition.name,
          marketId: market.id,
          marketLabel:
            MARKET_TABS.find((t) => t.key === market.market_type)?.label || market.market_type,
          selectionId: sel.id,
          selectionCode: sel.code,
          selectionLabel: sel.label,
          odds,
        },
      ];
    });
  }

  async function handleSaveBetSlip() {
    setSlipError(null);
    setSlipNotice(null);
    setSlipLoading(true);
    try {
      const res = await fetch("/api/betslips", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          selectionIds: picks.map((p) => p.selectionId),
          stake: Math.max(0, Number(stake) || 0),
        }),
      });
      const data = await res.json();
      if (!res.ok) {
        setSlipError(data.error || "Failed to save bet slip");
        return;
      }
      setSlipNotice({ title: "Bet Slip Saved", code: data.slip.bet_code });
    } finally {
      setSlipLoading(false);
    }
  }

  async function handlePlaceBet() {
    if (!user) {
      router.push("/login");
      return;
    }
    setSlipError(null);
    setSlipNotice(null);
    setSlipLoading(true);
    try {
      const res = await fetch("/api/bets", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          selectionIds: picks.map((p) => p.selectionId),
          stake: Number(stake) || 0,
          expectedCombinedOdds: Number(combinedOdds.toFixed(3)),
        }),
      });
      const data = await res.json();
      if (!res.ok) {
        setSlipError(data.error || "Failed to place bet");
        return;
      }
      setBalance(Number(data.bet.new_balance));
      setPicks([]);
      setSlipNotice({ title: "Bet Placed Successfully", code: data.bet.bet_code });
    } finally {
      setSlipLoading(false);
    }
  }

  async function handleLoadBetCode(e: React.FormEvent) {
    e.preventDefault();
    if (!codeInput.trim()) return;
    setSlipError(null);
    setSlipNotice(null);
    setSlipLoading(true);
    try {
      const res = await fetch(`/api/betslips/${encodeURIComponent(codeInput.trim())}`);
      const data = await res.json();
      if (!res.ok) {
        setSlipError(data.error || "Bet code not found");
        return;
      }

      const loadedPicks: SlipPick[] = (data.slip.bet_selections || []).map(
        (bs: {
          odds_at_selection: number;
          fixture: {
            id: string;
            competition: { name: string } | null;
            home_team: { name: string } | null;
            away_team: { name: string } | null;
          };
          market: { id: string; market_type: string };
          selection: { id: string; code: string; label: string; odds: OddItem | OddItem[] | null };
        }) => {
          const liveOdd = bs.selection?.odds
            ? Array.isArray(bs.selection.odds)
              ? Number(bs.selection.odds[0]?.decimal_odds)
              : Number(bs.selection.odds.decimal_odds)
            : Number(bs.odds_at_selection);

          return {
            fixtureId: bs.fixture.id,
            matchLabel: `${bs.fixture.home_team?.name || "Home"} vs ${bs.fixture.away_team?.name || "Away"}`,
            competitionName: bs.fixture.competition?.name || "",
            marketId: bs.market.id,
            marketLabel:
              MARKET_TABS.find((t) => t.key === bs.market.market_type)?.label ||
              bs.market.market_type,
            selectionId: bs.selection.id,
            selectionCode: bs.selection.code,
            selectionLabel: bs.selection.label,
            odds: liveOdd || Number(bs.odds_at_selection),
          };
        }
      );

      setPicks(loadedPicks);
      if (Number(data.slip.stake) > 0) setStake(String(data.slip.stake));
      setSlipNotice({
        title: `Loaded ${data.slip.status.toUpperCase()} slip`,
        code: data.slip.bet_code,
      });
      setCodeInput("");
    } finally {
      setSlipLoading(false);
    }
  }

  function copyCode(code: string) {
    navigator.clipboard.writeText(code);
    setCopied(true);
    setTimeout(() => setCopied(false), 1500);
  }

  async function handleLogout() {
    await fetch("/api/auth/logout", { method: "POST" });
    router.refresh();
  }

  const combinedOdds = picks.reduce((acc, p) => acc * p.odds, 1);
  const numericStake = Math.max(0, Number(stake) || 0);
  const potentialReturn = picks.length > 0 ? numericStake * combinedOdds : 0;

  return (
    <div className="min-h-screen bg-background text-foreground flex flex-col">
      {/* TOP NAVBAR */}
      <header className="sticky top-0 z-30 border-b border-border bg-card/95 backdrop-blur">
        <div className="max-w-[1440px] mx-auto px-4 h-16 flex items-center justify-between gap-4">
          <div className="flex items-center gap-3">
            <Link href="/" className="flex items-center gap-2 font-bold text-xl tracking-tight">
              <span className="h-8 w-8 rounded-md bg-primary text-primary-foreground flex items-center justify-center font-black">
                S
              </span>
              <span>{appName}</span>
            </Link>
            <Badge variant="outline" className="hidden sm:inline-flex border-primary/40 text-primary text-xs">
              SmartOdds Engine
            </Badge>
          </div>

          <div className="flex-1 max-w-md hidden md:block">
            <div className="relative">
              <Search className="h-4 w-4 text-muted-foreground absolute left-3 top-1/2 -translate-y-1/2" />
              <Input
                value={searchQuery}
                onChange={(e) => setSearchQuery(e.target.value)}
                placeholder="Search teams or competitions..."
                className="pl-9 bg-background border-border"
              />
            </div>
          </div>

          <div className="flex items-center gap-2">
            {user ? (
              <>
                <Link href="/dashboard">
                  <Button variant="secondary" size="sm" className="gap-2">
                    <Wallet className="h-4 w-4 text-primary" />
                    <span className="font-semibold">
                      {user.currency} {balance.toFixed(2)}
                    </span>
                  </Button>
                </Link>
                {(user.role === "admin" || user.role === "super_admin") && (
                  <Link href="/admin">
                    <Button variant="outline" size="sm" className="gap-1.5 border-accent/40 text-accent">
                      <Shield className="h-4 w-4" />
                      <span className="hidden sm:inline">Admin</span>
                    </Button>
                  </Link>
                )}
                <Button variant="ghost" size="icon" onClick={handleLogout} title="Sign Out">
                  <LogOut className="h-4 w-4 text-muted-foreground" />
                </Button>
              </>
            ) : (
              <>
                <Link href="/login">
                  <Button variant="ghost" size="sm">Sign In</Button>
                </Link>
                <Link href="/register">
                  <Button size="sm">Register</Button>
                </Link>
              </>
            )}
          </div>
        </div>
        <div className="md:hidden px-4 pb-3">
          <div className="relative">
            <Search className="h-4 w-4 text-muted-foreground absolute left-3 top-1/2 -translate-y-1/2" />
            <Input
              value={searchQuery}
              onChange={(e) => setSearchQuery(e.target.value)}
              placeholder="Search teams or competitions..."
              className="pl-9 h-9 text-xs bg-background border-border"
            />
          </div>
        </div>
        <div className="md:hidden px-4 pb-3">
          <div className="relative">
            <Search className="h-4 w-4 text-muted-foreground absolute left-3 top-1/2 -translate-y-1/2" />
            <Input
              value={searchQuery}
              onChange={(e) => setSearchQuery(e.target.value)}
              placeholder="Search teams or competitions..."
              className="pl-9 h-9 text-xs bg-background border-border"
            />
          </div>
        </div>
      </header>

      {/* MAIN 3-COLUMN SPORTSBOOK GRID */}
      <div className="max-w-[1440px] w-full mx-auto flex-1 grid grid-cols-1 lg:grid-cols-12 gap-4 p-4">
        {/* LEFT SIDEBAR */}
        <aside className="lg:col-span-3 xl:col-span-2 space-y-3">
          <div className="rounded-lg border border-border bg-card p-2 space-y-1">
            <button
              onClick={() => handleSelectView("popular")}
              className={`w-full flex items-center gap-2.5 px-3 py-2 rounded-md text-sm font-medium transition ${
                activeView === "popular"
                  ? "bg-primary/15 text-primary"
                  : "text-foreground hover:bg-secondary"
              }`}
            >
              <Flame className="h-4 w-4" />
              Popular
            </button>
            <button
              onClick={() => handleSelectView("live")}
              className={`w-full flex items-center gap-2.5 px-3 py-2 rounded-md text-sm font-medium transition ${
                activeView === "live"
                  ? "bg-red-500/15 text-red-400"
                  : "text-foreground hover:bg-secondary"
              }`}
            >
              <Radio className="h-4 w-4" />
              Live Now
            </button>
          </div>

          <div className="rounded-lg border border-border bg-card p-2 space-y-1">
            <div className="px-3 py-1.5 text-xs font-semibold uppercase tracking-wider text-muted-foreground">
              Countries
            </div>
            {countries.map((country) => {
              const isOpen = Boolean(expandedCountries[country.code]);
              return (
                <div key={country.id}>
                  <button
                    onClick={() => toggleCountry(country.code)}
                    className="w-full flex items-center justify-between px-3 py-2 rounded-md text-sm font-medium hover:bg-secondary transition"
                  >
                    <span className="flex items-center gap-2">
                      <span className="text-xs font-mono text-muted-foreground">{country.code}</span>
                      <span>{country.name}</span>
                    </span>
                    {isOpen ? (
                      <ChevronDown className="h-4 w-4 text-muted-foreground" />
                    ) : (
                      <ChevronRight className="h-4 w-4 text-muted-foreground" />
                    )}
                  </button>
                  {isOpen && (
                    <div className="ml-4 pl-2 border-l border-border space-y-0.5 my-1">
                      {country.competitions.map((comp) => (
                        <button
                          key={comp.id}
                          onClick={() => handleSelectCompetition(comp.slug)}
                          className={`w-full text-left px-2.5 py-1.5 rounded text-xs transition ${
                            selectedSlug === comp.slug
                              ? "bg-primary/15 text-primary font-semibold"
                              : "text-muted-foreground hover:text-foreground hover:bg-secondary/60"
                          }`}
                        >
                          {comp.name}
                        </button>
                      ))}
                    </div>
                  )}
                </div>
              );
            })}
          </div>
        </aside>

        {/* CENTER: MATCH LIST & MARKETS */}
        <main className="lg:col-span-6 xl:col-span-7 space-y-4">
          <div className="flex flex-wrap items-center justify-between gap-2 rounded-lg border border-border bg-card p-2">
            <div className="flex items-center gap-1.5 overflow-x-auto pb-1 sm:pb-0 sm:flex-wrap no-scrollbar">
              {MARKET_TABS.map((tab) => (
                <button
                  key={tab.key}
                  onClick={() => setActiveMarket(tab.key)}
                  className={`shrink-0 px-3 py-1.5 rounded-md text-xs font-semibold transition ${
                    activeMarket === tab.key
                      ? "bg-primary text-primary-foreground"
                      : "bg-secondary text-muted-foreground hover:text-foreground"
                  }`}
                >
                  {tab.label}
                </button>
              ))}
            </div>
            <span className="text-xs text-muted-foreground px-2">{fixtures.length} matches</span>
          </div>

          {loading ? (
            <div className="rounded-lg border border-border bg-card p-10 text-center text-sm text-muted-foreground">
              Loading matches...
            </div>
          ) : fixtures.length === 0 ? (
            <div className="rounded-lg border border-border bg-card p-10 text-center space-y-2">
              <Trophy className="h-8 w-8 text-muted-foreground mx-auto" />
              <p className="text-sm font-medium">No matches found for this view.</p>
              <p className="text-xs text-muted-foreground">
                Try Popular, another league, or wait for scheduled kickoffs.
              </p>
            </div>
          ) : (
            <div className="space-y-2.5">
              {fixtures.map((fixture) => {
                const market = fixture.markets.find((m) => m.market_type === activeMarket);
                const selections = sortSelections(market?.selections || []);
                const isLive = fixture.status === "live";

                return (
                  <div
                    key={fixture.id}
                    className={`rounded-lg border bg-card p-3.5 transition ${
                      isLive
                        ? "border-red-500/40 hover:border-red-500/70"
                        : "border-border hover:border-primary/40"
                    }`}
                  >
                    <div className="flex items-center justify-between text-xs text-muted-foreground mb-2.5">
                      <div className="flex items-center gap-2">
                        <span className="font-medium text-foreground/80">
                          {fixture.competition.country?.code} · {fixture.competition.name}
                        </span>
                        {fixture.round && <span>· {fixture.round}</span>}
                      </div>
                      <div className="flex items-center gap-2">
                        <button type="button" onClick={() => setSelectedFixtureId(fixture.id)} className="text-[11px] font-medium text-primary hover:underline">All Markets</button>
                        {isLive ? (
                          <span className="inline-flex items-center gap-1.5 rounded bg-red-500/15 border border-red-500/30 px-2 py-0.5 text-[11px] font-bold text-red-400">
                            <span className="h-1.5 w-1.5 rounded-full bg-red-400 animate-pulse" />
                            LIVE {fixture.live_minute ?? 1}&apos;
                          </span>
                        ) : (
                          <span>{formatKickoff(fixture.kickoff_at)}</span>
                        )}
                      </div>
                    </div>

                    <div className="grid grid-cols-1 sm:grid-cols-12 gap-3 items-center">
                      {/* Teams & Live Scoreline */}
                      <div onClick={() => setSelectedFixtureId(fixture.id)} className="sm:col-span-6 space-y-1.5 cursor-pointer group" title="Open Live Match Center">
                        <div className="flex items-center justify-between gap-2 pr-2">
                          <div className="flex items-center gap-2.5 min-w-0">
                            <span className="h-6 w-6 shrink-0 rounded bg-secondary text-[10px] font-bold flex items-center justify-center text-muted-foreground">
                              {teamInitials(fixture.home_team.name)}
                            </span>
                            <span className="text-sm font-semibold truncate">
                              {fixture.home_team.name}
                            </span>
                          </div>
                          {isLive && (
                            <span className="font-mono text-sm font-bold text-emerald-400">
                              {fixture.live_home_score ?? 0}
                            </span>
                          )}
                        </div>
                        <div className="flex items-center justify-between gap-2 pr-2">
                          <div className="flex items-center gap-2.5 min-w-0">
                            <span className="h-6 w-6 shrink-0 rounded bg-secondary text-[10px] font-bold flex items-center justify-center text-muted-foreground">
                              {teamInitials(fixture.away_team.name)}
                            </span>
                            <span className="text-sm font-semibold truncate">
                              {fixture.away_team.name}
                            </span>
                          </div>
                          {isLive && (
                            <span className="font-mono text-sm font-bold text-emerald-400">
                              {fixture.live_away_score ?? 0}
                            </span>
                          )}
                        </div>
                      </div>

                      {/* Odds Buttons */}
                      <div className="sm:col-span-6 flex items-center gap-1.5 justify-end">
                        {selections.length === 0 ? (
                          <span className="text-xs text-muted-foreground">Market unavailable</span>
                        ) : (
                          selections.map((sel) => {
                            const oddVal = getDecimalOdds(sel);
                            const isSelected = picks.some((p) => p.selectionId === sel.id);
                            const suspended = market?.status !== "open" || !oddVal;

                            return (
                              <button
                                key={sel.id}
                                disabled={suspended}
                                onClick={() => market && togglePick(fixture, market, sel)}
                                className={`flex-1 min-w-[64px] rounded-md px-2 py-2 text-center border transition ${
                                  suspended
                                    ? "border-border bg-secondary/40 text-muted-foreground cursor-not-allowed opacity-50"
                                    : isSelected
                                      ? "border-primary bg-primary text-primary-foreground font-bold"
                                      : "border-border bg-background hover:border-primary/60 hover:bg-secondary"
                                }`}
                              >
                                <div className="text-[10px] opacity-80">{sel.code}</div>
                                <div className="text-sm font-bold">
                                  {oddVal ? oddVal.toFixed(2) : "-"}
                                </div>
                              </button>
                            );
                          })
                        )}
                      </div>
                    </div>
                  </div>
                );
              })}
            </div>
          )}
        </main>

        {/* RIGHT PANEL: BET SLIP & BET CODE LOADER */}
        <aside className={`lg:col-span-3 space-y-3 ${mobileSlipOpen ? "fixed inset-0 z-50 bg-background/95 p-4 overflow-y-auto lg:static lg:bg-transparent lg:p-0" : "hidden lg:block"}`}>
          <div className="sticky top-20 rounded-lg border border-border bg-card overflow-hidden">
            <div className="px-4 py-3 border-b border-border flex items-center justify-between">
              <div className="flex items-center gap-2 font-semibold text-sm">
                <Ticket className="h-4 w-4 text-primary" />
                <span>Bet Slip</span>
                <Badge variant="secondary" className="text-xs">{picks.length}</Badge>
              </div>
              <div className="flex items-center gap-2">
                {picks.length > 0 && (
                  <button
                    onClick={() => {
                      setPicks([]);
                      setSlipError(null);
                      setSlipNotice(null);
                    }}
                    className="text-xs text-muted-foreground hover:text-red-400 flex items-center gap-1"
                  >
                    <Trash2 className="h-3.5 w-3.5" />
                    Clear
                  </button>
                )}
                <button
                  type="button"
                  onClick={() => setMobileSlipOpen(false)}
                  className="lg:hidden rounded bg-secondary px-2 py-1 text-xs font-semibold text-foreground"
                >
                  Close
                </button>
              </div>
            </div>

            <div className="p-4 space-y-3">
              <form onSubmit={handleLoadBetCode} className="flex gap-1.5">
                <Input
                  value={codeInput}
                  onChange={(e) => setCodeInput(e.target.value)}
                  placeholder="Enter code (SPT-...)"
                  className="h-8 text-xs bg-background uppercase"
                />
                <Button type="submit" size="sm" variant="secondary" className="h-8 text-xs" disabled={slipLoading}>
                  Load
                </Button>
              </form>

              {slipError && (
                <div className="rounded-md bg-destructive/15 border border-destructive/30 px-3 py-2 text-xs text-red-400">
                  {slipError}
                </div>
              )}

              {slipNotice && (
                <div className="rounded-md bg-primary/15 border border-primary/30 px-3 py-2 text-xs space-y-1">
                  <div className="font-semibold text-primary">{slipNotice.title}</div>
                  {slipNotice.code && (
                    <div className="flex items-center justify-between bg-background/80 rounded px-2 py-1">
                      <span className="font-mono font-bold text-foreground">{slipNotice.code}</span>
                      <button
                        type="button"
                        onClick={() => copyCode(slipNotice.code!)}
                        className="text-muted-foreground hover:text-primary"
                        title="Copy bet code"
                      >
                        {copied ? <Check className="h-3.5 w-3.5 text-primary" /> : <Copy className="h-3.5 w-3.5" />}
                      </button>
                    </div>
                  )}
                </div>
              )}

              {picks.length === 0 ? (
                <p className="text-xs text-muted-foreground text-center py-6">
                  Click any odds button to add selections, or load a saved bet code above.
                </p>
              ) : (
                <>
                  <div className="space-y-2 max-h-72 overflow-y-auto pr-1">
                    {picks.map((pick) => (
                      <div
                        key={pick.selectionId}
                        className="rounded-md border border-border bg-background p-2.5 text-xs space-y-1"
                      >
                        <div className="flex items-start justify-between gap-2">
                          <span className="font-semibold text-foreground">{pick.matchLabel}</span>
                          <button
                            onClick={() =>
                              setPicks((prev) =>
                                prev.filter((p) => p.selectionId !== pick.selectionId)
                              )
                            }
                            className="text-muted-foreground hover:text-red-400"
                          >
                            ×
                          </button>
                        </div>
                        <div className="flex items-center justify-between text-muted-foreground">
                          <span>
                            {pick.marketLabel}: <strong className="text-primary">{pick.selectionLabel}</strong>
                          </span>
                          <span className="font-bold text-foreground">{pick.odds.toFixed(2)}</span>
                        </div>
                      </div>
                    ))}
                  </div>

                  <div className="border-t border-border pt-3 space-y-2 text-xs">
                    <div className="flex items-center justify-between">
                      <span className="text-muted-foreground">Stake ({user?.currency || "USD"})</span>
                      <Input
                        type="number"
                        min="1"
                        step="1"
                        value={stake}
                        onChange={(e) => setStake(e.target.value)}
                        className="w-24 h-8 text-right bg-background"
                      />
                    </div>
                    <div className="flex items-center justify-between">
                      <span className="text-muted-foreground">Combined Odds</span>
                      <span className="font-bold text-accent">{combinedOdds.toFixed(2)}</span>
                    </div>
                    <div className="flex items-center justify-between text-sm">
                      <span className="font-medium">Potential Return</span>
                      <span className="font-bold text-primary">
                        {user?.currency || "USD"} {potentialReturn.toFixed(2)}
                      </span>
                    </div>
                  </div>

                  <div className="pt-1 space-y-2">
                    <Button className="w-full" onClick={handlePlaceBet} disabled={slipLoading}>
                      {slipLoading ? "Processing..." : user ? "Place Bet" : "Sign In to Place Bet"}
                    </Button>
                    <Button
                      variant="outline"
                      className="w-full"
                      onClick={handleSaveBetSlip}
                      disabled={slipLoading}
                    >
                      Save & Generate Bet Code
                    </Button>
                  </div>
                </>
              )}
            </div>
          </div>
        </aside>
      </div>

      {/* MOBILE FLOATING BET SLIP BUTTON */}
      {!mobileSlipOpen && (
        <div className="lg:hidden fixed bottom-4 left-4 right-4 z-40">
          <button
            type="button"
            onClick={() => setMobileSlipOpen(true)}
            className="w-full flex items-center justify-between rounded-xl bg-primary px-4 py-3 text-primary-foreground shadow-lg shadow-primary/25 font-semibold text-sm"
          >
            <span className="flex items-center gap-2">
              <Ticket className="h-4 w-4" />
              Bet Slip ({picks.length})
            </span>
            <span>
              {picks.length > 0 ? `Odds ${combinedOdds.toFixed(2)}` : "Load Code / Open"}
            </span>
          </button>
        </div>
      )}
      {/* LIVE MATCH CENTER MODAL */}
      {selectedFixture && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-black/75 p-4 backdrop-blur-sm"
          onClick={() => setSelectedFixtureId(null)}
        >
          <div
            className="w-full max-w-2xl max-h-[88vh] overflow-y-auto rounded-xl border border-border bg-card shadow-2xl"
            onClick={(e) => e.stopPropagation()}
          >
            {/* Modal Header */}
            <div className="sticky top-0 z-10 flex items-center justify-between border-b border-border bg-card/95 px-5 py-3.5 backdrop-blur">
              <div className="text-xs text-muted-foreground">
                <span className="font-semibold text-foreground">
                  {selectedFixture.competition.country?.code} · {selectedFixture.competition.name}
                </span>
                {selectedFixture.round && <span> · {selectedFixture.round}</span>}
              </div>
              <button
                type="button"
                onClick={() => setSelectedFixtureId(null)}
                className="rounded-md bg-secondary px-2.5 py-1 text-xs font-semibold text-foreground hover:bg-secondary/80"
              >
                Close
              </button>
            </div>

            {/* Scoreboard */}
            <div className="border-b border-border bg-background/60 px-5 py-5 text-center space-y-3">
              <div>
                {selectedFixture.status === "live" ? (
                  <span className="inline-flex items-center gap-1.5 rounded-full bg-red-500/15 border border-red-500/30 px-3 py-0.5 text-xs font-bold text-red-400">
                    <span className="h-1.5 w-1.5 rounded-full bg-red-400 animate-pulse" />
                    LIVE {selectedFixture.live_minute ?? 1}&apos;
                  </span>
                ) : (
                  <span className="text-xs font-medium text-muted-foreground">
                    Kickoff: {formatKickoff(selectedFixture.kickoff_at)}
                  </span>
                )}
              </div>

              <div className="grid grid-cols-3 items-center gap-3">
                <div className="text-right font-bold text-sm sm:text-base">
                  {selectedFixture.home_team.name}
                </div>
                <div className="font-mono text-2xl sm:text-3xl font-black text-emerald-400">
                  {selectedFixture.status === "live"
                    ? `${selectedFixture.live_home_score ?? 0} - ${selectedFixture.live_away_score ?? 0}`
                    : "vs"}
                </div>
                <div className="text-left font-bold text-sm sm:text-base">
                  {selectedFixture.away_team.name}
                </div>
              </div>

              {selectedFixture.status === "live" && (
                <div className="inline-flex items-center gap-2 rounded-md border border-border bg-card px-3 py-1 text-xs text-muted-foreground">
                  <span>Corners:</span>
                  <span className="font-mono font-bold text-foreground">
                    {selectedFixture.live_home_corners ?? 0} - {selectedFixture.live_away_corners ?? 0}
                  </span>
                  <span className="text-[11px]">
                    (Total {(selectedFixture.live_home_corners ?? 0) + (selectedFixture.live_away_corners ?? 0)})
                  </span>
                </div>
              )}
            </div>

            {/* All 9 Markets */}
            <div className="p-5 space-y-4">
              {MARKET_TABS.map((tab) => {
                const mkt = selectedFixture.markets.find((m) => m.market_type === tab.key);
                const sels = sortSelections(mkt?.selections || []);
                if (!mkt || sels.length === 0) return null;

                return (
                  <div key={tab.key} className="space-y-2">
                    <div className="flex items-center justify-between text-xs font-semibold text-muted-foreground">
                      <span>{tab.label}</span>
                      {mkt.status !== "open" && (
                        <span className="text-[10px] uppercase text-amber-400">{mkt.status}</span>
                      )}
                    </div>
                    <div className="grid grid-cols-2 sm:grid-cols-4 gap-2">
                      {sels.map((sel) => {
                        const oddVal = getDecimalOdds(sel);
                        const isSelected = picks.some((p) => p.selectionId === sel.id);
                        const suspended = mkt.status !== "open" || !oddVal;

                        return (
                          <button
                            key={sel.id}
                            disabled={suspended}
                            onClick={() => togglePick(selectedFixture, mkt, sel)}
                            className={`rounded-md px-3 py-2 text-center border transition ${
                              suspended
                                ? "border-border bg-secondary/40 text-muted-foreground cursor-not-allowed opacity-50"
                                : isSelected
                                  ? "border-primary bg-primary text-primary-foreground font-bold"
                                  : "border-border bg-background hover:border-primary/60 hover:bg-secondary"
                            }`}
                          >
                            <div className="text-[11px] opacity-80 truncate">{sel.label}</div>
                            <div className="text-sm font-bold">
                              {oddVal ? oddVal.toFixed(2) : "-"}
                            </div>
                          </button>
                        );
                      })}
                    </div>
                  </div>
                );
              })}
            </div>
          </div>
        </div>
      )}
    </div>
  );
}