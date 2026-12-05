"use server";

import { revalidatePath } from "next/cache";
import { redirect } from "next/navigation";
import { prisma } from "@/lib/prisma";
import { requireVerifiedUser } from "@/lib/session";
import { containsBlockedContent } from "@/lib/moderation";

export type ProgramFormState = { error?: string };

type RoundInput = { exerciseId: string };

export async function saveProgramAction(
  _prev: ProgramFormState,
  formData: FormData,
): Promise<ProgramFormState> {
  let user;
  try {
    user = await requireVerifiedUser();
  } catch {
    return { error: "VERIFY_REQUIRED" };
  }

  const locale = String(formData.get("locale") || "ru") === "en" ? "en" : "ru";
  const name = String(formData.get("name") || "").trim();
  const prepareSec = Number(formData.get("prepareSec"));
  const workSec = Number(formData.get("workSec"));
  const restSec = Number(formData.get("restSec"));
  const rounds = Number(formData.get("rounds"));
  const roundsRaw = String(formData.get("roundsJson") || "[]");

  if (name.length < 2 || name.length > 80 || containsBlockedContent(name)) {
    return { error: containsBlockedContent(name) ? "PROFANITY" : "INVALID" };
  }
  if (
    !Number.isInteger(prepareSec) || prepareSec < 0 || prepareSec > 30 ||
    !Number.isInteger(workSec) || workSec < 1 || workSec > 3600 ||
    !Number.isInteger(restSec) || restSec < 0 || restSec > 3600 ||
    !Number.isInteger(rounds) || rounds < 1 || rounds > 99
  ) {
    return { error: "INVALID" };
  }

  let input: RoundInput[];
  try {
    input = JSON.parse(roundsRaw);
  } catch {
    return { error: "INVALID" };
  }
  if (!Array.isArray(input) || input.length !== rounds) return { error: "INVALID" };
  if (input.some((round) => !round?.exerciseId)) return { error: "EMPTY" };

  const exercises = await prisma.exercise.findMany({
    where: {
      id: { in: input.map((round) => round.exerciseId) },
      status: "ACTIVE",
      OR: [{ visibility: "PUBLIC" }, { authorId: user.id }],
    },
    include: { media: true },
  });
  const byId = new Map(exercises.map((exercise) => [exercise.id, exercise]));

  let total = 0;
  const seen = new Set<string>();
  for (const round of input) {
    const exercise = byId.get(round.exerciseId);
    if (!exercise) return { error: "INVALID" };
    const roundSize = exercise.media.reduce((sum, media) => sum + media.size, 0);
    if (roundSize > 1024 * 1024) return { error: "ROUND_LIMIT" };
    for (const media of exercise.media) {
      if (!seen.has(media.storageKey)) {
        seen.add(media.storageKey);
        total += media.size;
      }
    }
  }
  if (total > 10 * 1024 * 1024) return { error: "PACKAGE_LIMIT" };

  const program = await prisma.program.create({
    data: {
      authorId: user.id,
      name,
      prepareSec,
      workSec,
      restSec,
      rounds,
      items: {
        create: input.map((round, index) => ({
          round: index + 1,
          exerciseId: round.exerciseId,
          intervalSec: 10,
        })),
      },
    },
  });

  revalidatePath(`/${locale}/my`);
  redirect(`/${locale}/programs/${program.id}`);
}
