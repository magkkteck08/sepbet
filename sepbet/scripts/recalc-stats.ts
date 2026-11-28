import dotenv from "dotenv";
dotenv.config({ path: ".env.local" });
dotenv.config();

import { recalculateStatsAndRatings } from "../src/modules/statistics/engine";

async function run() {
  console.log("Recalculating team statistics and Elo ratings...");
  const summary = await recalculateStatsAndRatings();
  console.log("✓ Done:", summary);
}

run().catch((err) => {
  console.error("Stats recalculation failed:", err);
  process.exit(1);
});
