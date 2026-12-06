"use server";

import { revalidatePath } from "next/cache";
import { redirect } from "next/navigation";
import { auth } from "@/auth";
import { prisma } from "@/lib/prisma";
import { containsBlockedContent } from "@/lib/moderation";
import { deleteObject } from "@/lib/storage";
import { requireVerifiedUser } from "@/lib/session";

export type InteractionState = { error?: string; ok?: boolean };

export async function rateExerciseAction(
  _prev: InteractionState,
  formData: FormData,
): Promise<InteractionState> {
  let user;
  try {
    user = await requireVerifiedUser();
  } catch {
    return { error: "VERIFY_REQUIRED" };
  }

  const exerciseId = String(formData.get("exerciseId") || "");
  const stars = Number(formData.get("stars"));
  if (!Number.isInteger(stars) || stars < 1 || stars > 5) {
    return { error: "RATING_RANGE" };
  }

  const exercise = await prisma.exercise.findUnique({
    where: { id: exerciseId },
    select: { authorId: true, visibility: true, status: true },
  });
  if (!exercise || exercise.status !== "ACTIVE" || exercise.visibility !== "PUBLIC") {
    return { error: "NOT_FOUND" };
  }
  if (exercise.authorId === user.id) return { error: "RATE_OWN" };

  await prisma.rating.upsert({
    where: { exerciseId_userId: { exerciseId, userId: user.id } },
    update: { stars },
    create: { exerciseId, userId: user.id, stars },
  });

  const aggregate = await prisma.rating.aggregate({
    where: { exerciseId },
    _avg: { stars: true },
    _count: { stars: true },
  });

  await prisma.exercise.update({
    where: { id: exerciseId },
    data: {
      ratingAvg: aggregate._avg.stars ?? 0,
      ratingCount: aggregate._count.stars,
    },
  });

  revalidatePath("/ru");
  revalidatePath("/en");
  revalidatePath(`/ru/exercises/${exerciseId}`);
  revalidatePath(`/en/exercises/${exerciseId}`);
  return { ok: true };
}

export async function reportExerciseAction(
  _prev: InteractionState,
  formData: FormData,
): Promise<InteractionState> {
  let user;
  try {
    user = await requireVerifiedUser();
  } catch {
    return { error: "VERIFY_REQUIRED" };
  }

  const exerciseId = String(formData.get("exerciseId") || "");
  const reason = String(formData.get("reason") || "").trim();
  const comment = String(formData.get("comment") || "").trim();
  if (reason.length < 2 || reason.length > 80) return { error: "INVALID" };
  if (comment && containsBlockedContent(comment)) return { error: "PROFANITY" };

  const exercise = await prisma.exercise.findUnique({
    where: { id: exerciseId },
    select: { authorId: true, visibility: true },
  });
  if (!exercise || exercise.visibility !== "PUBLIC") return { error: "NOT_FOUND" };
  if (exercise.authorId === user.id) return { error: "REPORT_OWN" };

  await prisma.$transaction(async (tx) => {
    const existing = await tx.report.findUnique({
      where: { exerciseId_userId: { exerciseId, userId: user.id } },
    });
    if (existing) return;
    await tx.report.create({
      data: { exerciseId, userId: user.id, reason, comment: comment || null },
    });
    const count = await tx.report.count({
      where: { exerciseId, status: "OPEN" },
    });
    await tx.exercise.update({
      where: { id: exerciseId },
      data: {
        reportCount: count,
        ...(count >= 3 ? { status: "HIDDEN" } : {}),
      },
    });
  });

  return { ok: true };
}

export async function deleteExerciseAction(formData: FormData) {
  const session = await auth();
  const userId = session?.user?.id;
  if (!userId) throw new Error("UNAUTHORIZED");
  const locale = String(formData.get("locale") || "ru") === "en" ? "en" : "ru";
  const exerciseId = String(formData.get("exerciseId") || "");
  const exercise = await prisma.exercise.findUnique({
    where: { id: exerciseId },
    include: { media: true },
  });
  if (!exercise) redirect(`/${locale}/my`);
  if (exercise.authorId !== userId && session?.user?.role !== "ADMIN") {
    throw new Error("FORBIDDEN");
  }
  const usedInPrograms = await prisma.programItem.count({ where: { exerciseId } });
  if (usedInPrograms > 0) {
    redirect(`/${locale}/exercises/${exerciseId}?error=inUse`);
  }
  await Promise.all(exercise.media.map((media) => deleteObject(media.storageKey)));
  await prisma.exercise.delete({ where: { id: exerciseId } });
  revalidatePath(`/${locale}/my`);
  revalidatePath(`/${locale}`);
  redirect(`/${locale}/my`);
}
