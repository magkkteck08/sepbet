import crypto from "crypto";
import { createAdminClient } from "@/lib/supabase/admin";
import { PLATFORM_CONFIG } from "@/lib/config";

export function generateDemoBtcAddress(userId: string): string {
  const hash = crypto.createHash("sha256").update(`sporta-btc:${userId}`).digest("hex");
  return `bc1q${hash.slice(0, 38)}`;
}

export async function getUserDashboardData(userId: string) {
  const supabase = createAdminClient();

  const [walletRes, betsRes, slipsRes, depositsRes, withdrawalsRes, txRes] = await Promise.all([
    supabase.from("wallets").select("id, balance, currency, updated_at").eq("user_id", userId).single(),
    supabase
      .from("bets")
      .select(
        `
        id, stake, combined_odds, potential_return, status, created_at,
        bet_slip:bet_slips (
          bet_code,
          bet_selections (
            id, odds_at_selection,
            selection:selections (code, label, odds (decimal_odds)),
            market:markets (market_type),
            fixture:fixtures (
              id, status, kickoff_at, live_minute, live_home_score, live_away_score,
              home_team:teams!fixtures_home_team_id_fkey (name),
              away_team:teams!fixtures_away_team_id_fkey (name),
              match_results (home_score, away_score)
            )
          )
        )
      `
      )
      .eq("user_id", userId)
      .order("created_at", { ascending: false })
      .limit(30),
    supabase
      .from("bet_slips")
      .select("id, bet_code, stake, combined_odds, potential_return, status, created_at")
      .eq("user_id", userId)
      .eq("status", "saved")
      .order("created_at", { ascending: false })
      .limit(20),
    supabase
      .from("deposits")
      .select("id, amount, currency, method, btc_address, tx_reference, proof_url, status, review_note, created_at")
      .eq("user_id", userId)
      .order("created_at", { ascending: false })
      .limit(20),
    supabase
      .from("withdrawals")
      .select("id, amount, currency, destination, status, review_note, created_at")
      .eq("user_id", userId)
      .order("created_at", { ascending: false })
      .limit(20),
    supabase
      .from("transactions")
      .select("id, amount, currency, transaction_type, payment_method, status, reference_id, created_at")
      .eq("user_id", userId)
      .order("created_at", { ascending: false })
      .limit(40),
  ]);

  return {
    wallet: walletRes.data ?? { balance: 0, currency: PLATFORM_CONFIG.defaultCurrency },
    btcDepositAddress: generateDemoBtcAddress(userId),
    bets: betsRes.data ?? [],
    savedSlips: slipsRes.data ?? [],
    deposits: depositsRes.data ?? [],
    withdrawals: withdrawalsRes.data ?? [],
    transactions: txRes.data ?? [],
  };
}

export async function createDepositRequest(params: {
  userId: string;
  amount: number;
  method: "bitcoin" | "manual";
  txReference: string;
  proofUrl?: string;
}) {
  const supabase = createAdminClient();

  const { data: wallet, error: wErr } = await supabase
    .from("wallets")
    .select("id, currency")
    .eq("user_id", params.userId)
    .single();

  if (wErr || !wallet) {
    throw new Error("User wallet not found");
  }

  const btcAddress = params.method === "bitcoin" ? generateDemoBtcAddress(params.userId) : null;

  const { data: tx, error: txErr } = await supabase
    .from("transactions")
    .insert({
      user_id: params.userId,
      wallet_id: wallet.id,
      amount: params.amount,
      currency: wallet.currency,
      transaction_type: "deposit",
      payment_method: params.method,
      status: "pending",
      reference_id: params.txReference.trim(),
    })
    .select("id")
    .single();

  if (txErr || !tx) {
    throw new Error(txErr?.message || "Failed to log deposit transaction");
  }

  const { data: deposit, error: depErr } = await supabase
    .from("deposits")
    .insert({
      user_id: params.userId,
      transaction_id: tx.id,
      amount: params.amount,
      currency: wallet.currency,
      method: params.method,
      btc_address: btcAddress,
      tx_reference: params.txReference.trim(),
      proof_url: params.proofUrl?.trim() || null,
      status: "pending",
    })
    .select("id, amount, currency, method, status, tx_reference, created_at")
    .single();

  if (depErr || !deposit) {
    throw new Error(depErr?.message || "Failed to create deposit request");
  }

  return deposit;
}

export async function createWithdrawalRequest(params: {
  userId: string;
  amount: number;
  destination: string;
}) {
  const supabase = createAdminClient();
  const { data, error } = await supabase.rpc("request_withdrawal_atomic", {
    p_user_id: params.userId,
    p_amount: params.amount,
    p_destination: params.destination.trim(),
  });

  if (error) {
    throw new Error(error.message);
  }

  return data;
}