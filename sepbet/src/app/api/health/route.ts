import { NextResponse } from "next/server";
import { PLATFORM_CONFIG } from "@/lib/config";

export async function GET() {
  return NextResponse.json({
    status: "ok",
    platform: PLATFORM_CONFIG.appName,
    timestamp: new Date().toISOString(),
    supabaseConfigured:
      Boolean(process.env.NEXT_PUBLIC_SUPABASE_URL) &&
      process.env.NEXT_PUBLIC_SUPABASE_ANON_KEY !== "your-anon-key",
  });
}
