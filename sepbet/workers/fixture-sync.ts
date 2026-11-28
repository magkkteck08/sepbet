import dotenv from "dotenv"; dotenv.config({ path: ".env.local" }); dotenv.config();

async function runFixtureSync() {
  console.log(`[Fixture Sync Worker] Ready at ${new Date().toISOString()}`);
}

runFixtureSync().catch((err) => {
  console.error("[Fixture Sync Worker] Fatal error:", err);
  process.exit(1);
});

