import { z } from "zod";

export const saveBetSlipSchema = z.object({
  selectionIds: z.array(z.string().uuid()).min(1, "Select at least one outcome").max(20),
  stake: z.number().min(0).max(1000000).optional().default(0),
});

export const placeBetSchema = z.object({
  selectionIds: z.array(z.string().uuid()).min(1, "Select at least one outcome").max(20),
  stake: z.number().positive("Stake must be greater than 0").max(1000000),
  expectedCombinedOdds: z.number().positive().optional(),
});
