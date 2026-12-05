"use server";

import { revalidatePath } from "next/cache";
import { auth } from "@/auth";
import { prisma } from "@/lib/prisma";
import { deleteObject } from "@/lib/storage";

async function requireAdmin() {
  const session = await auth();
  if (session?.user?.role !== "ADMIN") throw new Error("FORBIDDEN");
  return session;
}

export async function resolveReportAction(formData: FormData) {
  await requireAdmin();
  const reportId = String(formData.get("reportId") || "");
  const decision = String(formData.get("decision") || "RESOLVED");
  if (!["RESOLVED", "DISMISSED"].includes(decision)) return;
  await prisma.report.update({
    where: { id: reportId },
    data: { status: decision as "RESOLVED" | "DISMISSED" },
  });
  revalidatePath("/ru/admin");
  revalidatePath("/en/admin");
}

export async function setExerciseStatusAction(formData: FormData) {
  await requireAdmin();
  const exerciseId = String(formData.get("exerciseId") || "");
  const status = String(formData.get("status") || "");
  if (!["ACTIVE", "HIDDEN", "REMOVED"].includes(status)) return;

  if (status === "ACTIVE") {
    await prisma.$transaction([
      prisma.exercise.update({
        where: { id: exerciseId },
        data: { status: "ACTIVE", reportCount: 0 },
      }),
      prisma.report.updateMany({
        where: { exerciseId, status: "OPEN" },
        data: { status: "RESOLVED" },
      }),
    ]);
  } else if (status === "REMOVED") {
    const exercise = await prisma.exercise.findUnique({
      where: { id: exerciseId },
      include: { media: true },
    });
    if (exercise) {
      await Promise.all(exercise.media.map((media) => deleteObject(media.storageKey)));
      await prisma.exercise.delete({ where: { id: exerciseId } });
    }
  } else {
    await prisma.exercise.update({
      where: { id: exerciseId },
      data: { status: "HIDDEN" },
    });
  }

  revalidatePath("/ru/admin");
  revalidatePath("/en/admin");
  revalidatePath("/ru");
  revalidatePath("/en");
}
