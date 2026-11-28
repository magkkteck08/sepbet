import { createClient } from "@/lib/supabase/server";
import { createAdminClient } from "@/lib/supabase/admin";
import { PLATFORM_CONFIG } from "@/lib/config";

export type UserRole = "super_admin" | "admin" | "customer";

export interface AuthProfile {
  id: string;
  username: string;
  email: string;
  role: UserRole;
  status: "active" | "suspended";
  is_verified: boolean;
}

export async function getCurrentUser(): Promise<AuthProfile | null> {
  const supabase = await createClient();
  const {
    data: { user },
  } = await supabase.auth.getUser();

  if (!user) return null;

  const admin = createAdminClient();
  const { data } = await admin
    .from("users")
    .select("id, username, email, status, is_verified, roles(name)")
    .eq("id", user.id)
    .single();

  if (!data) return null;

  const roleObj = Array.isArray(data.roles) ? data.roles[0] : data.roles;

  return {
    id: data.id,
    username: data.username,
    email: data.email,
    role: (roleObj?.name as UserRole) ?? "customer",
    status: data.status as "active" | "suspended",
    is_verified: data.is_verified,
  };
}

export async function requireRole(allowed: UserRole[]): Promise<AuthProfile> {
  const profile = await getCurrentUser();
  if (!profile) {
    throw new Error("UNAUTHORIZED");
  }
  if (profile.status === "suspended") {
    throw new Error("ACCOUNT_SUSPENDED");
  }
  if (!allowed.includes(profile.role)) {
    throw new Error("FORBIDDEN");
  }
  return profile;
}

export async function registerCustomer(params: {
  username: string;
  email: string;
  password: string;
}) {
  const admin = createAdminClient();
  const normalizedUsername = params.username.trim();
  const normalizedEmail = params.email.trim().toLowerCase();

  // Check duplicate username (case-insensitive)
  const { data: existing } = await admin
    .from("users")
    .select("id")
    .ilike("username", normalizedUsername)
    .maybeSingle();

  if (existing) {
    return { error: "Username is already taken" };
  }

  // Get customer role id
  const { data: roleRow, error: roleErr } = await admin
    .from("roles")
    .select("id")
    .eq("name", "customer")
    .single();

  if (roleErr || !roleRow) {
    return { error: `Roles query failed: ${roleErr?.message || "no row found"}` };
  }

  // Create Supabase Auth user (auto-confirmed for prototype speed)
  const { data: authData, error: authErr } = await admin.auth.admin.createUser({
    email: normalizedEmail,
    password: params.password,
    email_confirm: true,
    user_metadata: { username: normalizedUsername },
  });

  if (authErr || !authData.user) {
    return { error: authErr?.message || "Failed to create account" };
  }

  const userId = authData.user.id;

  // Insert into public.users
  const { error: userErr } = await admin.from("users").insert({
    id: userId,
    username: normalizedUsername,
    email: normalizedEmail,
    role_id: roleRow.id,
    status: "active",
    is_verified: true,
  });

  if (userErr) {
    await admin.auth.admin.deleteUser(userId);
    return { error: userErr.message };
  }

  // Provision central wallet
  await admin.from("wallets").insert({
    user_id: userId,
    balance: 0,
    currency: PLATFORM_CONFIG.defaultCurrency,
  });

  return { userId };
}


