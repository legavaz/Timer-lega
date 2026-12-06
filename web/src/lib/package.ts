import { createHash } from "node:crypto";
import JSZip from "jszip";
import type {
  Program,
  ProgramItem,
  Exercise,
  ExerciseMedia,
  ExerciseTag,
  Tag,
} from "@prisma/client";
import { getObject } from "@/lib/storage";

export type ProgramWithItems = Program & {
  items: (ProgramItem & {
    exercise: Exercise & {
      media: ExerciseMedia[];
      tags: (ExerciseTag & { tag: Tag })[];
    };
  })[];
};

export class PackageError extends Error {
  constructor(public code: "ROUND_LIMIT" | "PACKAGE_LIMIT" | "EMPTY" | "MISSING") {
    super(code);
  }
}

const ROUND_LIMIT = 1024 * 1024;
const PACKAGE_LIMIT = 10 * 1024 * 1024;

export function exerciseMediaSize(exercise: { media: ExerciseMedia[] }) {
  return exercise.media.reduce((sum, media) => sum + media.size, 0);
}

export function itemMediaSize(item: ProgramWithItems["items"][number]) {
  return exerciseMediaSize(item.exercise);
}

export function packageSize(program: ProgramWithItems) {
  const keys = new Set<string>();
  let total = 0;
  for (const item of program.items) {
    for (const media of item.exercise.media) {
      if (!keys.has(media.storageKey)) {
        keys.add(media.storageKey);
        total += media.size;
      }
    }
  }
  return total;
}

export async function buildProgramPackage(program: ProgramWithItems) {
  if (!program.items.length) throw new PackageError("EMPTY");

  const sortedItems = [...program.items].sort((a, b) => a.position - b.position);

  type ExerciseMeta = {
    id: string;
    name: string;
    description: string;
    mediaIntervalSec: number;
    tags: Array<{ slug: string; nameRu: string; nameEn: string }>;
    media: Array<{ name: string; sha256: string; mime: string }>;
  };

  const exerciseMeta = new Map<string, ExerciseMeta>();
  const uniqueFiles = new Map<string, ExerciseMedia>();
  let total = 0;

  for (const item of sortedItems) {
    const exercise = item.exercise;
    const media = [...exercise.media].sort((a, b) => a.sortOrder - b.sortOrder);

    const itemBytes = media.reduce((sum, file) => sum + file.size, 0);
    if (itemBytes > ROUND_LIMIT) throw new PackageError("ROUND_LIMIT");

    const gif = media.find((file) => file.kind === "GIF");
    const files = gif ? [gif] : media.filter((file) => file.kind === "IMAGE");

    const fileMeta = [];
    for (const file of files) {
      const name = file.storageKey.split("/").pop() || `${item.position}-${file.id}`;
      if (!uniqueFiles.has(name)) {
        uniqueFiles.set(name, file);
        total += file.size;
      }
      fileMeta.push({
        name,
        sha256: await shaOf(file),
        mime: file.mime,
      });
    }

    if (!exerciseMeta.has(exercise.id)) {
      exerciseMeta.set(exercise.id, {
        id: exercise.id,
        name: exercise.name,
        description: exercise.description,
        mediaIntervalSec: exercise.mediaIntervalSec,
        tags: exercise.tags.map(({ tag }) => ({
          slug: tag.slug,
          nameRu: tag.nameRu,
          nameEn: tag.nameEn,
        })),
        media: fileMeta,
      });
    }
  }

  if (total > PACKAGE_LIMIT) throw new PackageError("PACKAGE_LIMIT");

  const items = sortedItems.map((item, index) => ({
    exerciseId: item.exerciseId,
    workSec: item.customTiming && item.workSec != null ? item.workSec : program.workSec,
    pauseBeforeSec:
      item.customTiming && item.pauseBeforeSec != null
        ? item.pauseBeforeSec
        : index === 0
          ? program.prepareSec
          : program.restSec,
    customTiming: item.customTiming,
  }));

  const manifest = {
    schemaVersion: 2,
    appVersion: "1.5.0",
    generatedBy: "timer-lega-web",
    mediaOptimized: true,
    name: program.name,
    defaults: {
      prepareSec: program.prepareSec,
      workSec: program.workSec,
      restSec: program.restSec,
    },
    exercises: [...exerciseMeta.values()],
    items,
  };

  const zip = new JSZip();
  zip.file("program.json", JSON.stringify(manifest));
  for (const [name, media] of uniqueFiles) {
    const bytes = await getObject(media.storageKey);
    if (!bytes) throw new PackageError("MISSING");
    zip.file(`media/${name}`, bytes, { createFolders: false });
  }

  const buffer = await zip.generateAsync({
    type: "nodebuffer",
    compression: "DEFLATE",
    compressionOptions: { level: 6 },
  });

  if (buffer.length > PACKAGE_LIMIT) throw new PackageError("PACKAGE_LIMIT");

  const safeName = program.name
    .replace(/[\\/:*?"<>|]/g, "_")
    .trim()
    .slice(0, 60) || "program";

  return { buffer, fileName: `${safeName}.timerprog` };
}

async function shaOf(media: ExerciseMedia) {
  const bytes = await getObject(media.storageKey);
  if (!bytes) throw new PackageError("MISSING");
  return createHash("sha256").update(bytes).digest("hex");
}
