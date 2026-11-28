import dotenv from "dotenv";
dotenv.config({ path: ".env.local" });
dotenv.config();

import { processMatchLifecycleTick } from "../src/modules/simulator/engine";

async function startMatchWorker() {
  console.log("[Match Engine] Started (parallel 36-min engine, max 35 live)...");

  const loop = async () => {
    const t0 = Date.now();
    try {
      const summary = await processMatchLifecycleTick();
      console.log(`[Match Engine] ${new Date().toLocaleTimeString()} (${Date.now() - t0}ms) ->`, summary);
    } catch (err) {
      console.error("[Match Engine] Tick error:", err);
    } finally {
      setTimeout(loop, 6000);
    }
  };

  loop();
}

startMatchWorker();