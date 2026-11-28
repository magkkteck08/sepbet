import { z } from "zod";

export const depositRequestSchema = z.object({
  amount: z.number().positive("Amount must be greater than 0").max(1000000),
  method: z.enum(["bitcoin", "manual"]),
  txReference: z.string().min(4, "Transaction reference is required").max(160),
  proofUrl: z.string().url("Enter a valid proof URL").optional().or(z.literal("")),
});

export const withdrawalRequestSchema = z.object({
  amount: z.number().positive("Amount must be greater than 0").max(1000000),
  destination: z.string().min(6, "Enter a valid wallet address or bank destination").max(200),
});
