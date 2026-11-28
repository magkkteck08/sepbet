import { z } from "zod";

export const createFixtureSchema = z
  .object({
    competitionId: z.string().uuid("Valid competitionId is required"),
    seasonId: z.string().uuid().optional(),
    homeTeamName: z.string().min(2, "Home team name is required"),
    awayTeamName: z.string().min(2, "Away team name is required"),
    kickoffAt: z.string().datetime({ message: "Valid ISO kickoffAt timestamp is required" }),
    round: z.string().max(64).optional(),
    isFeatured: z.boolean().optional().default(false),
  })
  .refine(
    (data) => data.homeTeamName.trim().toLowerCase() !== data.awayTeamName.trim().toLowerCase(),
    { message: "Home and away teams must be different", path: ["awayTeamName"] }
  );

export const updateFixtureSchema = z.object({
  kickoffAt: z.string().datetime().optional(),
  round: z.string().max(64).nullable().optional(),
  status: z.enum(["scheduled", "live", "finished", "postponed", "cancelled"]).optional(),
  isFeatured: z.boolean().optional(),
});

export const recordResultSchema = z.object({
  homeScore: z.number().int().min(0).max(99),
  awayScore: z.number().int().min(0).max(99),
  halfTimeHome: z.number().int().min(0).max(99).nullable().optional(),
  halfTimeAway: z.number().int().min(0).max(99).nullable().optional(),
});

export const importJsonSchema = z.object({
  competitionSlug: z.string().min(2),
  seasonName: z.string().min(4).optional().default("2026-27"),
  matches: z
    .array(
      z.object({
        round: z.string().optional(),
        date: z.string(),
        time: z.string().optional(),
        team1: z.string().min(1),
        team2: z.string().min(1),
        score: z
          .object({
            ft: z.tuple([z.number().int().min(0), z.number().int().min(0)]).optional(),
            ht: z.tuple([z.number().int().min(0), z.number().int().min(0)]).optional(),
          })
          .optional(),
      })
    )
    .min(1, "At least one match is required"),
});
