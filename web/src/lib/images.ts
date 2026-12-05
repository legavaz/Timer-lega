import sharp from "sharp";

export type MediaKind = "IMAGE" | "GIF";

export type ProcessedMedia = {
  kind: MediaKind;
  buffer: Buffer;
  mime: string;
  width: number;
  height: number;
  size: number;
};

export class MediaError extends Error {
  constructor(public code: "FILE_TYPE" | "MEDIA_LIMIT" | "INVALID") {
    super(code);
  }
}

const STATIC_MAX_BYTES = 200 * 1024;
const GIF_MAX_BYTES = 1024 * 1024;
const MAX_SIDE = 1024;

export async function processMedia(file: File): Promise<ProcessedMedia> {
  if (!file.size) throw new MediaError("INVALID");

  if (file.type === "image/gif") {
    if (file.size > GIF_MAX_BYTES) throw new MediaError("MEDIA_LIMIT");
    const buffer = Buffer.from(await file.arrayBuffer());
    const meta = await sharp(buffer, { animated: true }).metadata();
    return {
      kind: "GIF",
      buffer,
      mime: "image/gif",
      width: meta.width ?? 0,
      height: meta.height ?? 0,
      size: buffer.length,
    };
  }

  if (!["image/jpeg", "image/png", "image/webp"].includes(file.type)) {
    throw new MediaError("FILE_TYPE");
  }

  const input = Buffer.from(await file.arrayBuffer());
  let side = MAX_SIDE;
  let quality = 80;
  let output: Buffer | null = null;
  let width = 0;
  let height = 0;

  for (let attempt = 0; attempt < 7; attempt++) {
    const pipeline = sharp(input)
      .rotate()
      .resize({ width: side, height: side, fit: "inside", withoutEnlargement: true })
      .webp({ quality, effort: 4 });
    const { data, info } = await pipeline.toBuffer({ resolveWithObject: true });
    output = data;
    width = info.width;
    height = info.height;
    if (data.length <= STATIC_MAX_BYTES) break;
    if (quality > 55) {
      quality -= 10;
    } else {
      side = Math.max(500, Math.round(side * 0.85));
      quality = 72;
    }
  }

  if (!output || output.length > STATIC_MAX_BYTES * 1.15) {
    throw new MediaError("MEDIA_LIMIT");
  }

  return {
    kind: "IMAGE",
    buffer: output,
    mime: "image/webp",
    width,
    height,
    size: output.length,
  };
}
