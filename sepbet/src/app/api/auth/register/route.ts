import { NextResponse } from "next/server";
import { registerSchema } from "@/modules/authentication/schemas";
import { registerCustomer } from "@/modules/authentication/service";

export async function POST(request: Request) {
  try {
    const body = await request.json();
    const parsed = registerSchema.safeParse(body);

    if (!parsed.success) {
      return NextResponse.json(
        { error: parsed.error.issues[0]?.message || "Invalid input" },
        { status: 400 }
      );
    }

    const result = await registerCustomer({
      username: parsed.data.username,
      email: parsed.data.email,
      password: parsed.data.password,
    });

    if ("error" in result) {
      return NextResponse.json({ error: result.error }, { status: 400 });
    }

    return NextResponse.json({ ok: true, userId: result.userId }, { status: 201 });
  } catch {
    return NextResponse.json({ error: "Registration failed" }, { status: 500 });
  }
}
