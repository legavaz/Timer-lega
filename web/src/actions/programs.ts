"use server";

import { revalidatePath } from "next/cache";
import { redirect } from "next/navigation";
import { prisma } from "@/lib/prisma";
import { requireVerifiedUser } from "@/lib/session";
import { containsBlockedContent } from "@/lib/moderation";

export type ProgramFormState = { error?: string };

type ItemInput = {
  exerciseId: string;
  workSec?: number | null;
  pauseBeforeSec?: number | null;
  customTiming?: boolean;
};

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
  const programId = String(formData.get("id") || "").trim();
  const name = String(formData.get("name") || "").trim();
  const prepareSec = Number(formData.get("prepareSec"));
  const workSec = Number(formData.get("workSec"));
  const restSec = Number(formData.get("restSec"));
  const itemsRaw = String(formData.get("itemsJson") || "[]");

  if (name.length < 2 || name.length > 80 || containsBlockedContent(name)) {
    return { error: containsBlockedContent(name) ? "PROFANITY" : "INVALID" };
  }
  if (
    !Number.isInteger(prepareSec) || prepareSec < 0 || prepareSec > 30 ||
    !Number.isInteger(workSec) || workSec < 1 || workSec > 3600 ||
    !Number.isInteger(restSec) || restSec < 0 || restSec > 3600
  ) {
    return { error: "INVALID" };
  }

  let parsed: ItemInput[];
  try {
    parsed = JSON.parse(itemsRaw);
  } catch {
    return { error: "INVALID" };
  }
  if (!Array.isArray(parsed) || parsed.length < 1 || parsed.length > 100) {
    return { error: "INVALID" };
  }

  const items = [];
  for (const item of parsed) {
    const exerciseId = String(item?.exerciseId || "").trim();
    if (!exerciseId) return { error: "EMPTY" };

    const customTiming = Boolean(item?.customTiming);
    let itemWorkSec: number | null = null;
    let pauseBeforeSec: number | null = null;

    if (customTiming) {
      const itemWork = Number(item?.workSec);
      const itemPause = Number(item?.pauseBeforeSec);
      if (
        !Number.isInteger(itemWork) || itemWork < 1 || itemWork > 3600 ||
        !Number.isInteger(itemPause) || itemPause < 0 || itemPause > 3600
      ) {
        return { error: "INVALID" };
      }
      itemWorkSec = itemWork;
      pauseBeforeSec = itemPause;
    }

    items.push({ exerciseId, workSec: itemWorkSec, pauseBeforeSec, customTiming });
  }

  const existing = programId
    ? await prisma.program.findFirst({
        where: { id: programId, authorId: user.id },
        select: { id: true },
      })
    : null;
  if (programId && !existing) return { error: "NOT_FOUND" };

  const duplicate = await prisma.program.findFirst({
    where: {
      authorId: user.id,
      name: { equals: name, mode: "insensitive" },
      ...(existing ? { id: { not: existing.id } } : {}),
    },
    select: { id: true },
  });
  if (duplicate) return { error: "DUPLICATE" };

  const exercises = await prisma.exercise.findMany({
    where: {
      id: { in: [...new Set(items.map((item) => item.exerciseId))] },
      status: "ACTIVE",
      OR: [{ visibility: "PUBLIC" }, { authorId: user.id }],
    },
    include: { media: true },
  });
  const byId = new Map(exercises.map((exercise) => [exercise.id, exercise]));

  let total = 0;
  const seen = new Set<string>();
  for (const item of items) {
    const exercise = byId.get(item.exerciseId);
    if (!exercise) return { error: "INVALID" };
    const itemSize = exercise.media.reduce((sum, media) => sum + media.size, 0);
    if (itemSize > 1024 * 1024) return { error: "ROUND_LIMIT" };
    for (const media of exercise.media) {
      if (!seen.has(media.storageKey)) {
        seen.add(media.storageKey);
        total += media.size;
      }
    }
  }
  if (total > 10 * 1024 * 1024) return { error: "PACKAGE_LIMIT" };

  const programData = { name, prepareSec, workSec, restSec };
  const itemCreate = items.map((item, index) => ({
    position: index + 1,
    exerciseId: item.exerciseId,
    workSec: item.workSec,
    pauseBeforeSec: item.pauseBeforeSec,
    customTiming: item.customTiming,
  }));

  let savedId = existing?.id ?? "";
  if (existing) {
    await prisma.$transaction(async (tx) => {
      await tx.program.update({ where: { id: existing.id }, data: programData });
      await tx.programItem.deleteMany({ where: { programId: existing.id } });
      await tx.programItem.createMany({
        data: itemCreate.map((item) => ({ ...item, programId: existing.id })),
      });
    });
  } else {
    const created = await prisma.program.create({
      data: {
        authorId: user.id,
        ...programData,
        items: { create: itemCreate },
      },
    });
    savedId = created.id;
  }

  revalidatePath(`/${locale}/my`);
  revalidatePath(`/${locale}/programs/${savedId}`);
  revalidatePath(`/${locale}/programs/${savedId}/edit`);
  redirect(`/${locale}/programs/${savedId}`);
}
