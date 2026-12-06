import type { Prisma } from "@prisma/client";
import { prisma } from "@/lib/prisma";
import type { ExerciseCardData, ExerciseDetailData } from "@/lib/types";

const cardInclude = {
  author: { select: { name: true } },
  media: { orderBy: { sortOrder: "asc" as const }, take: 1, select: { id: true, kind: true } },
  tags: {
    include: { tag: true },
    orderBy: { tag: { kind: "asc" as const } },
  },
};

type CardRow = Prisma.ExerciseGetPayload<{ include: typeof cardInclude }>;

function toCard(row: CardRow & { author?: { name: string } }): ExerciseCardData {
  return {
    id: row.id,
    name: row.name,
    description: row.description,
    visibility: row.visibility,
    status: row.status,
    ratingAvg: row.ratingAvg,
    ratingCount: row.ratingCount,
    editedAt: row.editedAt,
    authorName: row.author.name,
    media: row.media,
    tags: row.tags.map(({ tag }) => ({
      slug: tag.slug,
      kind: tag.kind,
      nameRu: tag.nameRu,
      nameEn: tag.nameEn,
    })),
  };
}

export type ExerciseSort = "new" | "rating" | "popular";

export async function listPublicExercises(options: {
  q?: string;
  tag?: string;
  sort?: ExerciseSort;
  take?: number;
}): Promise<ExerciseCardData[]> {
  const q = options.q?.trim();
  const sort = options.sort ?? "rating";
  const where: Prisma.ExerciseWhereInput = {
    visibility: "PUBLIC",
    status: "ACTIVE",
    ...(q
      ? {
          OR: [
            { name: { contains: q, mode: "insensitive" } },
            { description: { contains: q, mode: "insensitive" } },
            { tags: { some: { tag: { OR: [{ nameRu: { contains: q, mode: "insensitive" } }, { nameEn: { contains: q, mode: "insensitive" } }] } } } },
          ],
        }
      : {}),
    ...(options.tag
      ? { tags: { some: { tag: { slug: options.tag } } } }
      : {}),
  };

  const orderBy: Prisma.ExerciseOrderByWithRelationInput[] =
    sort === "new"
      ? [{ createdAt: "desc" }]
      : sort === "popular"
        ? [{ ratingCount: "desc" }, { ratingAvg: "desc" }]
        : [{ ratingAvg: "desc" }, { ratingCount: "desc" }, { createdAt: "desc" }];

  const rows = await prisma.exercise.findMany({
    where,
    include: cardInclude,
    orderBy,
    take: options.take ?? 24,
  });
  return rows.map(toCard);
}

export async function listMyExercises(userId: string): Promise<ExerciseCardData[]> {
  const rows = await prisma.exercise.findMany({
    where: { authorId: userId, status: { not: "REMOVED" } },
    include: cardInclude,
    orderBy: { updatedAt: "desc" },
  });
  return rows.map(toCard);
}

const detailInclude = {
  author: { select: { id: true, name: true } },
  media: { orderBy: { sortOrder: "asc" as const } },
  tags: { include: { tag: true } },
};

export async function getExercise(
  id: string,
  viewer?: { id: string; role: "USER" | "ADMIN" } | null,
): Promise<ExerciseDetailData | null> {
  const row = await prisma.exercise.findUnique({
    where: { id },
    include: detailInclude,
  });
  if (!row || row.status === "REMOVED") return null;

  const isOwner = viewer?.id === row.authorId;
  const isAdmin = viewer?.role === "ADMIN";
  if (row.visibility === "PRIVATE" && !isOwner && !isAdmin) return null;
  if (row.status === "HIDDEN" && !isOwner && !isAdmin) return null;

  return {
    id: row.id,
    name: row.name,
    description: row.description,
    visibility: row.visibility,
    status: row.status,
    ratingAvg: row.ratingAvg,
    ratingCount: row.ratingCount,
    editedAt: row.editedAt,
    authorId: row.authorId,
    authorName: row.author.name,
    media: row.media.slice(0, 1).map((m) => ({ id: m.id, kind: m.kind })),
    tags: row.tags.map(({ tag }) => ({
      slug: tag.slug,
      kind: tag.kind,
      nameRu: tag.nameRu,
      nameEn: tag.nameEn,
    })),
    tagsAll: row.tags.map(({ tag }) => ({
      id: tag.id,
      slug: tag.slug,
      kind: tag.kind,
      nameRu: tag.nameRu,
      nameEn: tag.nameEn,
    })),
    mediaAll: row.media.map((m) => ({
      id: m.id,
      kind: m.kind,
      mime: m.mime,
      size: m.size,
      width: m.width,
      height: m.height,
    })),
  };
}

export async function getExerciseForEdit(id: string, userId: string) {
  return prisma.exercise.findFirst({
    where: { id, authorId: userId, status: { not: "REMOVED" } },
    include: {
      media: { orderBy: { sortOrder: "asc" } },
      tags: { include: { tag: true } },
    },
  });
}

export async function getMyExerciseOptions(userId: string) {
  return prisma.exercise.findMany({
    where: {
      OR: [
        { visibility: "PUBLIC", status: "ACTIVE" },
        { authorId: userId, status: "ACTIVE" },
      ],
    },
    include: {
      media: { orderBy: { sortOrder: "asc" } },
      tags: { include: { tag: true } },
    },
    orderBy: { name: "asc" },
  });
}

export async function getAllTags() {
  return prisma.tag.findMany({
    where: { kind: { not: "FREE" } },
    orderBy: [{ kind: "asc" }, { nameRu: "asc" }],
  });
}
