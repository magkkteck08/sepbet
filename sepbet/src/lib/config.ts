export const PLATFORM_CONFIG = {
  appName: process.env.NEXT_PUBLIC_APP_NAME || "Sporta",
  betCodePrefix: process.env.NEXT_PUBLIC_BET_CODE_PREFIX || "SPT",
  defaultCurrency: process.env.NEXT_PUBLIC_DEFAULT_CURRENCY || "USD",
  defaultBookmakerMargin: Number(process.env.DEFAULT_BOOKMAKER_MARGIN || 0.06),
} as const;
