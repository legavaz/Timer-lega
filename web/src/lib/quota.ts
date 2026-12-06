import { prisma } from "@/lib/prisma";

export const USER_STORAGE_LIMIT = 100 * 1024 * 1024;
export const GLOBAL_STORAGE_LIMIT = 10 * 1024 * 1024 * 1024;
export const EXERCISE_MEDIA_LIMIT = 1 * 1024 * 1024;
export const PROGRAM_PACKAGE_LIMIT = 10 * 1024 * 1024;

/** Суммарный размер медиа пользователя. Можно исключить текущее упражнение. */
export async function getUserMediaBytes(
  userId: string,
  excludeExerciseId?: string,
): Promise<number> {
  const result = await prisma.exerciseMedia.aggregate({
    _sum: { size: true },
    where: {
      exercise: {
        authorId: userId,
        ...(excludeExerciseId ? { id: { not: excludeExerciseId } } : {}),
      },
    },
  });
  return result._sum.size ?? 0;
}

/** Медиа всех пользователей без текущего упражнения. */
export async function getGlobalMediaBytes(excludeExerciseId?: string): Promise<number> {
  const result = await prisma.exerciseMedia.aggregate({
    _sum: { size: true },
    where: excludeExerciseId ? { exerciseId: { not: excludeExerciseId } } : {},
  });
  return result._sum.size ?? 0;
}

async function getDatabaseBytes(): Promise<number> {
  try {
    const rows = await prisma.$queryRaw<Array<{ size: bigint }>>`
      select pg_database_size(current_database()) as size
    `;
    return Number(rows[0]?.size ?? 0);
  } catch {
    return 0;
  }
}

export type StorageUsage = {
  mediaBytes: number;
  databaseBytes: number;
  usedBytes: number;
  limitBytes: number;
  percent: number;
};

export async function getGlobalStorageUsage(
  excludeExerciseId?: string,
): Promise<StorageUsage> {
  const [mediaBytes, databaseBytes] = await Promise.all([
    getGlobalMediaBytes(excludeExerciseId),
    getDatabaseBytes(),
  ]);
  const usedBytes = mediaBytes + databaseBytes;
  return {
    mediaBytes,
    databaseBytes,
    usedBytes,
    limitBytes: GLOBAL_STORAGE_LIMIT,
    percent: Math.min(100, (usedBytes / GLOBAL_STORAGE_LIMIT) * 100),
  };
}
