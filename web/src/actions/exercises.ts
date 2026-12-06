"use server";

import { randomUUID } from "node:crypto";
import { revalidatePath } from "next/cache";
import { redirect } from "next/navigation";
import { prisma } from "@/lib/prisma";
import { containsBlockedContent, slugifyTag } from "@/lib/moderation";
import { processMedia, MediaError, type ProcessedMedia } from "@/lib/images";
import { putObject, deleteObject } from "@/lib/storage";
import {
  EXERCISE_MEDIA_LIMIT,
  GLOBAL_STORAGE_LIMIT,
  USER_STORAGE_LIMIT,
  getGlobalStorageUsage,
  getUserMediaBytes,
} from "@/lib/quota";
import { requireVerifiedUser } from "@/lib/session";

export type ExerciseFormState = { error?: string };

function value(formData: FormData, key: string) {
  return String(formData.get(key) || "").trim();
}

function localeOf(formData: FormData) {
  return String(formData.get("locale") || "ru") === "en" ? "en" : "ru";
}

async function resolveFreeTags(raw: string) {
  const names = raw
    .split(",")
    .map((item) => item.trim())
    .filter(Boolean)
    .slice(0, 8);
  const ids: string[] = [];
  for (const name of names) {
    if (containsBlockedContent(name)) throw new Error("PROFANITY");
    const slug = `free:${slugifyTag(name)}`;
    if (!slug || slug === "free:") continue;
    const tag = await prisma.tag.upsert({
      where: { slug },
      update: {},
      create: {
        slug,
        kind: "FREE",
        nameRu: name,
        nameEn: name,
      },
    });
    ids.push(tag.id);
  }
  return ids;
}

export async function saveExerciseAction(
  _prev: ExerciseFormState,
  formData: FormData,
): Promise<ExerciseFormState> {
  let user;
  try {
    user = await requireVerifiedUser();
  } catch {
    return { error: "VERIFY_REQUIRED" };
  }

  const locale = localeOf(formData);
  const id = value(formData, "id");
  const name = value(formData, "name");
  const description = value(formData, "description");
  const visibility = value(formData, "visibility") === "PUBLIC" ? "PUBLIC" : "PRIVATE";
  const mediaMode = value(formData, "mediaMode") === "gif" ? "gif" : "images";

  if (name.length < 2 || name.length > 80 || description.length < 3) {
    return { error: "INVALID" };
  }
  if (containsBlockedContent(name) || containsBlockedContent(description)) {
    return { error: "PROFANITY" };
  }

  const existing = id
    ? await prisma.exercise.findFirst({
        where: { id, authorId: user.id, status: { not: "REMOVED" } },
        include: { media: true },
      })
    : null;
  if (id && !existing) return { error: "NOT_FOUND" };

  let freeTagIds: string[] = [];
  try {
    freeTagIds = await resolveFreeTags(value(formData, "freeTags"));
  } catch {
    return { error: "PROFANITY" };
  }

  const selectedTagIds = formData.getAll("tags").map(String).filter(Boolean);
  const allTagIds = Array.from(new Set([...selectedTagIds, ...freeTagIds]));

  const keepMediaIds = new Set(formData.getAll("keepMedia").map(String));
  const imageFiles = formData
    .getAll("images")
    .filter((item): item is File => item instanceof File && item.size > 0);
  const gifFile = formData.get("gif");

  const uploadedKeys: string[] = [];
  const newMedia: Array<ProcessedMedia & { key: string }> = [];

  try {
    if (mediaMode === "gif") {
      if (gifFile instanceof File && gifFile.size > 0) {
        const processed = await processMedia(gifFile);
        const key = `exercises/${randomUUID()}.gif`;
        await putObject(key, processed.buffer, processed.mime);
        uploadedKeys.push(key);
        newMedia.push({ ...processed, key });
      }
    } else {
      for (const file of imageFiles.slice(0, 8)) {
        const processed = await processMedia(file);
        const key = `exercises/${randomUUID()}.webp`;
        await putObject(key, processed.buffer, processed.mime);
        uploadedKeys.push(key);
        newMedia.push({ ...processed, key });
      }
    }
  } catch (error) {
    await Promise.all(uploadedKeys.map(deleteObject));
    if (error instanceof MediaError) {
      return { error: error.code === "FILE_TYPE" ? "FILE_TYPE" : "MEDIA_LIMIT" };
    }
    return { error: "GENERIC" };
  }

  const keptExisting = (existing?.media ?? []).filter((media) =>
    mediaMode === "gif" ? media.kind === "GIF" && keepMediaIds.has(media.id) : media.kind === "IMAGE" && keepMediaIds.has(media.id),
  );
  const keptSize = keptExisting.reduce((sum, media) => sum + media.size, 0);
  const newSize = newMedia.reduce((sum, media) => sum + media.size, 0);

  if (keptSize + newSize > EXERCISE_MEDIA_LIMIT) {
    await Promise.all(uploadedKeys.map(deleteObject));
    return { error: "MEDIA_LIMIT" };
  }

  if (mediaMode === "gif" && keptExisting.length === 0 && newMedia.length === 0) {
    await Promise.all(uploadedKeys.map(deleteObject));
    return { error: "INVALID" };
  }

  if (mediaMode === "gif" && keptExisting.length > 1) {
    await Promise.all(uploadedKeys.map(deleteObject));
    return { error: "INVALID" };
  }

  const addedSize = keptSize + newSize;
  if (addedSize > 0) {
    const userMediaBytes = await getUserMediaBytes(user.id, existing?.id);
    if (userMediaBytes + addedSize > USER_STORAGE_LIMIT) {
      await Promise.all(uploadedKeys.map(deleteObject));
      return { error: "USER_STORAGE_LIMIT" };
    }

    const globalUsage = await getGlobalStorageUsage(existing?.id);
    if (globalUsage.usedBytes + addedSize > GLOBAL_STORAGE_LIMIT) {
      await Promise.all(uploadedKeys.map(deleteObject));
      return { error: "STORAGE_LIMIT" };
    }
  }

  const mediaCreate = newMedia.map((media, index) => ({
    kind: media.kind,
    storageKey: media.key,
    mime: media.mime,
    size: media.size,
    width: media.width,
    height: media.height,
    sortOrder: keptExisting.length + index,
  }));

  const tagConnect = allTagIds.map((tagId) => ({ id: tagId }));

  let savedId = existing?.id ?? "";
  let removedKeys: string[] = [];

  try {
    if (existing) {
      const removeIds = existing.media
        .map((media) => media.id)
        .filter((mediaId) => !keptExisting.some((media) => media.id === mediaId));
      if (removeIds.length) {
        await prisma.exerciseMedia.deleteMany({ where: { id: { in: removeIds } } });
      }
      await prisma.exercise.update({
        where: { id: existing.id },
        data: {
          name,
          description,
          visibility,
          editedAt: new Date(),
          tags: {
            deleteMany: {},
            create: tagConnect.map((tag) => ({ tag: { connect: tag } })),
          },
          media: { create: mediaCreate },
        },
      });
      removedKeys = existing.media
        .filter((media) => removeIds.includes(media.id))
        .map((media) => media.storageKey);
    } else {
      const created = await prisma.exercise.create({
        data: {
          authorId: user.id,
          name,
          description,
          visibility,
          tags: { create: tagConnect.map((tag) => ({ tag: { connect: tag } })) },
          media: { create: mediaCreate },
        },
      });
      savedId = created.id;
    }
  } catch (error) {
    console.error("exercise save failed", error);
    await Promise.all(uploadedKeys.map(deleteObject));
    return { error: "GENERIC" };
  }

  await Promise.all(removedKeys.map(deleteObject));
  revalidatePath(`/${locale}`);
  revalidatePath(`/${locale}/my`);
  revalidatePath(`/${locale}/exercises/${savedId}`);
  redirect(`/${locale}/exercises/${savedId}`);
}
