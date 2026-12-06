import { createHash } from "node:crypto";
import JSZip from "jszip";
import type {
  Program,
  ProgramRound,
  Exercise,
  ExerciseMedia,
  ExerciseTag,
  Tag,
} from "@prisma/client";
import { getObject } from "@/lib/storage";

export type ProgramWithItems = Program & {
  items: (ProgramRound & {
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

export function roundMediaSize(round: ProgramWithItems["items"][number]) {
  return round.exercise.media.reduce((sum, media) => sum + media.size, 0);
}

export function packageSize(program: ProgramWithItems) {
  const keys = new Set<string>();
  let total = 0;
  for (const round of program.items) {
    for (const media of round.exercise.media) {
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

  const mediaByRound: Array<{
    round: number;
    type: "Images" | "Gif";
    intervalSec: number;
    files: Array<{ name: string; sha256: string; mime: string }>;
  }> = [];
  const exerciseMeta: Array<{
    round: number;
    id: string;
    name: string;
    description: string;
    tags: string[];
  }> = [];

  const uniqueFiles = new Map<string, ExerciseMedia>();
  let total = 0;

  for (const round of program.items) {
    exerciseMeta.push({
      round: round.round,
      id: round.exercise.id,
      name: round.exercise.name,
      description: round.exercise.description,
      tags: round.exercise.tags.map(({ tag }) => tag.nameRu),
    });

    const media = round.exercise.media.sort((a, b) => a.sortOrder - b.sortOrder);
    if (!media.length) continue;

    const roundBytes = media.reduce((sum, item) => sum + item.size, 0);
    if (roundBytes > ROUND_LIMIT) throw new PackageError("ROUND_LIMIT");

    const gif = media.find((item) => item.kind === "GIF");
    const files = gif ? [gif] : media.filter((item) => item.kind === "IMAGE");
    if (!files.length) continue;

    const fileMeta = [];
    for (const item of files) {
      const name = item.storageKey.split("/").pop() || `${round.round}-${item.id}`;
      const existing = uniqueFiles.get(name);
      if (!existing) {
        uniqueFiles.set(name, item);
        total += item.size;
      }
      fileMeta.push({
        name,
        sha256: await shaOf(item),
        mime: item.mime,
      });
    }

    mediaByRound.push({
      round: round.round,
      type: gif ? "Gif" : "Images",
      intervalSec: round.intervalSec,
      files: fileMeta,
    });
  }

  if (total > PACKAGE_LIMIT) throw new PackageError("PACKAGE_LIMIT");

  const manifest = {
    schemaVersion: 1,
    appVersion: "1.3.0",
    generatedBy: "timer-lega-web",
    mediaOptimized: true,
    name: program.name,
    prepareSec: program.prepareSec,
    workSec: program.workSec,
    restSec: program.restSec,
    rounds: program.rounds,
    mediaByRound,
    exercises: exerciseMeta,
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
