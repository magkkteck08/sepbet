import dotenv from "dotenv";
dotenv.config({ path: ".env.local" });
dotenv.config();

import { generateOddsForUpcomingFixtures } from "../src/modules/odds/engine";

async function runOddsWorker() {
  const limit = Number(process.argv[2] || 120);
  console.log(`[SmartOdds Worker] Pricing up to ${limit} upcoming fixtures...`);
  const summary = await generateOddsForUpcomingFixtures({ limit, reason: "scheduled_worker" });
  console.log("[SmartOdds Worker] ✓ Complete:", summary);
}

runOddsWorker().catch((err) => {
  console.error("[SmartOdds Worker] Fatal error:", err);
  process.exit(1);
});
