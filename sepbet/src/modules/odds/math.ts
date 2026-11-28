export interface TeamStrength {
  elo_rating: number;
  attack_strength: number;
  defense_strength: number;
  home_advantage: number;
}

export interface CalculatedSelection {
  code: string;
  label: string;
  probability: number;
  decimalOdds: number;
}

export interface CalculatedMarket {
  marketType: "match_result" | "double_chance" | "over_under" | "btts";
  line: number | null;
  selections: CalculatedSelection[];
}

const DEFAULT_STRENGTH: TeamStrength = {
  elo_rating: 1500,
  attack_strength: 1.0,
  defense_strength: 1.0,
  home_advantage: 1.15,
};

const FACTORIAL = [1, 1, 2, 6, 24, 120, 720, 5040, 40320];

function poissonPmf(k: number, lambda: number): number {
  return (Math.pow(lambda, k) * Math.exp(-lambda)) / FACTORIAL[k];
}

function clamp(val: number, min: number, max: number): number {
  return Math.max(min, Math.min(max, val));
}

function probToOdds(prob: number, margin: number): number {
  const safeProb = clamp(prob, 0.01, 0.98);
  const raw = 1 / (safeProb * (1 + margin));
  return Number(clamp(raw, 1.02, 50.0).toFixed(2));
}

export function calculateMatchMarkets(
  homeInput: Partial<TeamStrength> | null | undefined,
  awayInput: Partial<TeamStrength> | null | undefined,
  margin = 0.06
): {
  expectedHomeGoals: number;
  expectedAwayGoals: number;
  markets: CalculatedMarket[];
} {
  const home: TeamStrength = { ...DEFAULT_STRENGTH, ...homeInput };
  const away: TeamStrength = { ...DEFAULT_STRENGTH, ...awayInput };

  // Base expected goals from attack/defense strength + home advantage
  const baseGoals = 1.38;
  const homeAdvFactor = Math.sqrt(clamp(home.home_advantage, 1.0, 1.4));

  let lambdaHome = baseGoals * home.attack_strength * away.defense_strength * homeAdvFactor;
  let lambdaAway = (baseGoals * away.attack_strength * home.defense_strength) / homeAdvFactor;

  // Blend in Elo strength differential
  const eloDiff = home.elo_rating + 65 - away.elo_rating;
  const eloFactor = Math.pow(10, clamp(eloDiff, -400, 400) / 1400);
  lambdaHome = clamp(lambdaHome * eloFactor, 0.25, 4.2);
  lambdaAway = clamp(lambdaAway / eloFactor, 0.25, 4.2);

  // Build 9x9 Poisson scoreline probability matrix (0..8 goals each)
  let homeWin = 0;
  let draw = 0;
  let awayWin = 0;
  let over25 = 0;
  let bttsYes = 0;
  let totalProb = 0;

  for (let h = 0; h <= 8; h++) {
    const pH = poissonPmf(h, lambdaHome);
    for (let a = 0; a <= 8; a++) {
      const p = pH * poissonPmf(a, lambdaAway);
      totalProb += p;
      if (h > a) homeWin += p;
      else if (h === a) draw += p;
      else awayWin += p;

      if (h + a >= 3) over25 += p;
      if (h >= 1 && a >= 1) bttsYes += p;
    }
  }

  // Normalize to 1.0
  homeWin /= totalProb;
  draw /= totalProb;
  awayWin /= totalProb;
  over25 /= totalProb;
  const under25 = 1 - over25;
  bttsYes /= totalProb;
  const bttsNo = 1 - bttsYes;

  const dc1X = homeWin + draw;
  const dcX2 = draw + awayWin;
  const dc12 = homeWin + awayWin;

  const markets: CalculatedMarket[] = [
    {
      marketType: "match_result",
      line: null,
      selections: [
        { code: "1", label: "Home", probability: homeWin, decimalOdds: probToOdds(homeWin, margin) },
        { code: "X", label: "Draw", probability: draw, decimalOdds: probToOdds(draw, margin) },
        { code: "2", label: "Away", probability: awayWin, decimalOdds: probToOdds(awayWin, margin) },
      ],
    },
    {
      marketType: "double_chance",
      line: null,
      selections: [
        { code: "1X", label: "Home or Draw", probability: dc1X, decimalOdds: probToOdds(dc1X, margin) },
        { code: "X2", label: "Draw or Away", probability: dcX2, decimalOdds: probToOdds(dcX2, margin) },
        { code: "12", label: "Home or Away", probability: dc12, decimalOdds: probToOdds(dc12, margin) },
      ],
    },
    {
      marketType: "over_under",
      line: 2.5,
      selections: [
        { code: "O2.5", label: "Over 2.5", probability: over25, decimalOdds: probToOdds(over25, margin) },
        { code: "U2.5", label: "Under 2.5", probability: under25, decimalOdds: probToOdds(under25, margin) },
      ],
    },
    {
      marketType: "btts",
      line: null,
      selections: [
        { code: "YES", label: "Yes", probability: bttsYes, decimalOdds: probToOdds(bttsYes, margin) },
        { code: "NO", label: "No", probability: bttsNo, decimalOdds: probToOdds(bttsNo, margin) },
      ],
    },
  ];

  return {
    expectedHomeGoals: Number(lambdaHome.toFixed(2)),
    expectedAwayGoals: Number(lambdaAway.toFixed(2)),
    markets,
  };
}
