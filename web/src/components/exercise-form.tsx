"use client";

import { useActionState, useEffect, useRef, useState, type FormEvent } from "react";
import Link from "next/link";
import { ImagePlus, Loader2, Save, X } from "lucide-react";
import { useI18n } from "@/i18n/provider";
import { saveExerciseAction, type ExerciseFormState } from "@/actions/exercises";
import { formatBytes } from "@/lib/format";

type Tag = { id: string; slug: string; kind: string; nameRu: string; nameEn: string };
type Media = { id: string; kind: "IMAGE" | "GIF"; mime: string; size: number };

type Existing = {
  id: string;
  name: string;
  description: string;
  visibility: "PUBLIC" | "PRIVATE";
  media: Media[];
  tagIds: string[];
  mediaIntervalSec: number;
} | null;

function errorText(code: string | undefined, dict: ReturnType<typeof useI18n>["dict"]) {
  if (!code) return "";
  const map: Record<string, string> = {
    VERIFY_REQUIRED: dict.errors.verifyRequired,
    INVALID: dict.errors.invalid,
    PROFANITY: dict.errors.profanity,
    FILE_TYPE: dict.errors.fileType,
    MEDIA_LIMIT: dict.errors.mediaLimit,
    USER_STORAGE_LIMIT: dict.errors.userStorageLimit,
    STORAGE_LIMIT: dict.errors.storageLimit,
    NOT_FOUND: dict.errors.notFound,
    GENERIC: dict.errors.generic,
  };
  return map[code] ?? dict.errors.generic;
}

const IMAGE_TYPES = ["image/jpeg", "image/png", "image/webp"];

type Picked = { file: File; url: string };

function filesOf(input: HTMLInputElement | null): File[] {
  return input?.files ? Array.from(input.files) : [];
}

function keyOf(file: File) {
  return `${file.name}:${file.size}:${file.lastModified}`;
}

function pick(files: File[]): Picked[] {
  return files.map((file) => ({ file, url: URL.createObjectURL(file) }));
}

function assignFiles(input: HTMLInputElement | null, files: File[]) {
  if (!input) return;
  try {
    const transfer = new DataTransfer();
    for (const file of files) transfer.items.add(file);
    input.files = transfer.files;
  } catch {
    // Very old browsers cannot build a FileList; the picker still works.
  }
}

function FileThumb({ picked }: { picked: Picked }) {
  return (
    // eslint-disable-next-line @next/next/no-img-element
    <img src={picked.url} alt="" className="aspect-square w-full object-cover" />
  );
}

export function ExerciseForm({
  locale,
  tags,
  existing,
}: {
  locale: "ru" | "en";
  tags: Tag[];
  existing: Existing;
}) {
  const { dict } = useI18n();
  const [state, submit, pending] = useActionState<ExerciseFormState, FormData>(
    saveExerciseAction,
    {},
  );
  const initialMode = existing?.media.some((media) => media.kind === "GIF") ? "gif" : "images";
  const [mode, setMode] = useState<"images" | "gif">(initialMode);
  const [newImages, setNewImages] = useState<Picked[]>([]);
  const [gifFile, setGifFile] = useState<Picked | null>(null);
  const [name, setName] = useState(existing?.name ?? "");
  const [description, setDescription] = useState(existing?.description ?? "");
  const [mediaIntervalSec, setMediaIntervalSec] = useState(existing?.mediaIntervalSec ?? 10);
  const [attempted, setAttempted] = useState(false);
  const imagesInput = useRef<HTMLInputElement>(null);
  const gifInput = useRef<HTMLInputElement>(null);
  const errorBox = useRef<HTMLDivElement>(null);

  const nameMissing = name.trim().length < 2;
  const descriptionMissing = description.trim().length < 3;
  const fieldErrors = [
    ...(nameMissing ? [dict.exercise.nameRequired] : []),
    ...(descriptionMissing ? [dict.exercise.descriptionRequired] : []),
  ];

  useEffect(() => {
    if (attempted && fieldErrors.length) {
      errorBox.current?.scrollIntoView({ behavior: "smooth", block: "center" });
    }
    // Двигаем экран только в момент попытки сохранения.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [attempted]);

  useEffect(() => {
    function onPaste(event: ClipboardEvent) {
      const pasted = Array.from(event.clipboardData?.items ?? [])
        .filter((item) => item.kind === "file")
        .map((item) => item.getAsFile())
        .filter((file): file is File => Boolean(file));
      if (!pasted.length) return;

      if (mode === "gif") {
        const gif = pasted.find((file) => file.type === "image/gif");
        if (!gif) return;
        event.preventDefault();
        setGifFile({ file: gif, url: URL.createObjectURL(gif) });
        assignFiles(gifInput.current, [gif]);
        return;
      }

      const images = pasted.filter((file) => IMAGE_TYPES.includes(file.type));
      if (!images.length) return;
      event.preventDefault();
      const current = filesOf(imagesInput.current);
      const seen = new Set(current.map(keyOf));
      const fresh = images.filter((file) => !seen.has(keyOf(file)));
      if (!fresh.length) return;
      assignFiles(imagesInput.current, [...current, ...fresh]);
      setNewImages((previous) => [...previous, ...pick(fresh)]);
    }

    window.addEventListener("paste", onPaste);
    return () => window.removeEventListener("paste", onPaste);
  }, [mode]);

  function removeNewImage(index: number) {
    const removed = newImages[index];
    if (removed) URL.revokeObjectURL(removed.url);
    const next = newImages.filter((_, position) => position !== index);
    assignFiles(imagesInput.current, next.map((item) => item.file));
    setNewImages(next);
  }

  function removeGif() {
    if (gifFile) URL.revokeObjectURL(gifFile.url);
    assignFiles(gifInput.current, []);
    setGifFile(null);
  }

  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (pending) return;
    if (nameMissing || descriptionMissing) {
      setAttempted(true);
      return;
    }
    setAttempted(false);
    submit(new FormData(event.currentTarget));
  }

  const grouped = ["PURPOSE", "MUSCLE", "EQUIPMENT", "DIFFICULTY"].map((kind) => ({
    kind,
    items: tags.filter((tag) => tag.kind === kind),
  }));

  return (
    <form
      onSubmit={handleSubmit}
      noValidate
      className="grid gap-6 lg:grid-cols-[1.3fr_0.7fr]"
    >
      <input type="hidden" name="locale" value={locale} />
      {existing ? <input type="hidden" name="id" value={existing.id} /> : null}

      <div className="space-y-5">
        <div className="card space-y-4 p-5">
          <label className="block text-xs font-semibold uppercase tracking-wide text-muted">
            {dict.exercise.name}
            <input
              name="name"
              value={name}
              onChange={(event) => setName(event.target.value)}
              required
              maxLength={80}
              aria-invalid={attempted && nameMissing}
              className={`mt-2 h-12 w-full rounded-xl border bg-background px-4 text-base text-foreground outline-none focus:border-accent/60 ${
                attempted && nameMissing ? "border-red-500" : "border-border"
              }`}
            />
            {attempted && nameMissing ? (
              <span className="mt-1.5 block text-[11px] normal-case tracking-normal text-red-400">
                {dict.exercise.nameRequired}
              </span>
            ) : null}
          </label>
          <label className="block text-xs font-semibold uppercase tracking-wide text-muted">
            {dict.exercise.description}
            <textarea
              name="description"
              value={description}
              onChange={(event) => setDescription(event.target.value)}
              required
              rows={6}
              maxLength={2000}
              aria-invalid={attempted && descriptionMissing}
              className={`mt-2 w-full rounded-xl border bg-background p-4 text-sm leading-relaxed text-foreground outline-none focus:border-accent/60 ${
                attempted && descriptionMissing ? "border-red-500" : "border-border"
              }`}
            />
            {attempted && descriptionMissing ? (
              <span className="mt-1.5 block text-[11px] normal-case tracking-normal text-red-400">
                {dict.exercise.descriptionRequired}
              </span>
            ) : null}
          </label>
        </div>

        <div className="card p-5">
          <div className="flex items-center justify-between gap-3">
            <div>
              <p className="text-xs font-semibold uppercase tracking-wide text-muted">
                {dict.exercise.media}
              </p>
              <p className="mt-1 text-xs text-muted">{dict.exercise.mediaHint}</p>
            </div>
            <div className="flex rounded-full border border-border bg-background p-1 text-xs">
              <button
                type="button"
                onClick={() => setMode("images")}
                className={`rounded-full px-3 py-1.5 ${mode === "images" ? "bg-surface-2 text-foreground" : "text-muted"}`}
              >
                {dict.common.images}
              </button>
              <button
                type="button"
                onClick={() => setMode("gif")}
                className={`rounded-full px-3 py-1.5 ${mode === "gif" ? "bg-surface-2 text-foreground" : "text-muted"}`}
              >
                {dict.common.gif}
              </button>
            </div>
          </div>
          <input type="hidden" name="mediaMode" value={mode} />
          <label className="mt-4 flex flex-wrap items-center justify-between gap-3 rounded-xl border border-border bg-background px-3 py-2 text-xs text-muted">
            {dict.exercise.mediaInterval}
            <input
              name="mediaIntervalSec"
              type="number"
              min={1}
              max={3600}
              value={mediaIntervalSec}
              onChange={(event) => setMediaIntervalSec(Number(event.target.value))}
              className="h-9 w-24 rounded-lg border border-border bg-background px-2 text-right text-sm text-foreground outline-none focus:border-accent/60"
            />
          </label>

          {mode === "images" ? (
            <div className="mt-4 space-y-3">
              {existing?.media.filter((media) => media.kind === "IMAGE").length ? (
                <div className="grid grid-cols-3 gap-2 sm:grid-cols-4">
                  {existing.media
                    .filter((media) => media.kind === "IMAGE")
                    .map((media) => (
                      <label
                        key={media.id}
                        className="group relative overflow-hidden rounded-xl border border-border"
                      >
                        <img
                          src={`/api/media/${media.id}`}
                          alt=""
                          className="aspect-square w-full object-cover"
                        />
                        <span className="absolute left-2 top-2">
                          <input
                            type="checkbox"
                            name="keepMedia"
                            value={media.id}
                            defaultChecked
                            className="size-4 accent-[var(--accent)]"
                          />
                        </span>
                        <span className="absolute bottom-1 right-1 rounded bg-black/70 px-1 text-[9px] text-white">
                          {formatBytes(media.size)}
                        </span>
                      </label>
                    ))}
                </div>
              ) : null}
              {newImages.length ? (
                <div className="grid grid-cols-3 gap-2 sm:grid-cols-4">
                  {newImages.map((picked, index) => (
                    <div
                      key={`${picked.file.name}-${picked.file.size}-${index}`}
                      className="group relative overflow-hidden rounded-xl border border-accent/40"
                    >
                      <FileThumb picked={picked} />
                      <span className="absolute bottom-1 left-1 rounded bg-black/70 px-1 text-[9px] text-white">
                        {formatBytes(picked.file.size)}
                      </span>
                      <button
                        type="button"
                        onClick={() => removeNewImage(index)}
                        aria-label={dict.exercise.remove}
                        className="absolute right-1 top-1 grid size-6 place-items-center rounded-full bg-black/70 text-white transition hover:bg-black/90"
                      >
                        <X className="size-3.5" />
                      </button>
                    </div>
                  ))}
                </div>
              ) : null}
              <label className="flex cursor-pointer flex-col items-center justify-center gap-1 rounded-xl border border-dashed border-border bg-background px-4 py-8 text-sm text-muted transition hover:border-accent/50 hover:text-foreground">
                <span className="flex items-center gap-2">
                  <ImagePlus className="size-4" />
                  {dict.exercise.addImages}
                </span>
                <span className="text-[11px] text-muted/80">{dict.exercise.pasteHint}</span>
                <input
                  ref={imagesInput}
                  type="file"
                  name="images"
                  multiple
                  accept="image/jpeg,image/png,image/webp"
                  onChange={(event) => {
                    newImages.forEach((picked) => URL.revokeObjectURL(picked.url));
                    setNewImages(pick(filesOf(event.currentTarget)));
                  }}
                  className="sr-only"
                />
              </label>
            </div>
          ) : (
            <div className="mt-4 space-y-3">
              {existing?.media
                .filter((media) => media.kind === "GIF")
                .map((media) => (
                  <div key={media.id} className="flex items-center gap-3 rounded-xl border border-border p-2">
                    {/* eslint-disable-next-line @next/next/no-img-element */}
                    <img
                      src={`/api/media/${media.id}`}
                      alt=""
                      className="size-16 rounded-lg object-cover"
                    />
                    <span className="text-xs text-muted">{formatBytes(media.size)}</span>
                    {!gifFile ? <input type="hidden" name="keepMedia" value={media.id} /> : null}
                  </div>
                ))}
              {gifFile ? (
                <div className="flex items-center gap-3 rounded-xl border border-accent/40 p-2">
                  <div className="size-16 overflow-hidden rounded-lg">
                    <FileThumb picked={gifFile} />
                  </div>
                  <span className="text-xs text-muted">{formatBytes(gifFile.file.size)}</span>
                  <button
                    type="button"
                    onClick={removeGif}
                    aria-label={dict.exercise.remove}
                    className="ml-auto grid size-8 place-items-center rounded-full border border-border text-muted transition hover:text-foreground"
                  >
                    <X className="size-4" />
                  </button>
                </div>
              ) : null}
              <label className="flex cursor-pointer flex-col items-center justify-center gap-1 rounded-xl border border-dashed border-border bg-background px-4 py-8 text-sm text-muted transition hover:border-accent/50 hover:text-foreground">
                <span className="flex items-center gap-2">
                  <ImagePlus className="size-4" />
                  {dict.exercise.addGif}
                </span>
                <span className="text-[11px] text-muted/80">{dict.exercise.pasteHint}</span>
                <input
                  ref={gifInput}
                  type="file"
                  name="gif"
                  accept="image/gif"
                  onChange={(event) => {
                    const next = filesOf(event.currentTarget)[0];
                    if (next) setGifFile({ file: next, url: URL.createObjectURL(next) });
                  }}
                  className="sr-only"
                />
              </label>
            </div>
          )}
        </div>
      </div>

      <aside className="space-y-5">
        <div className="card p-5">
          <p className="text-xs font-semibold uppercase tracking-wide text-muted">
            {dict.exercise.visibility}
          </p>
          <p className="mt-1 text-xs text-muted">{dict.exercise.visibilityHint}</p>
          <div className="mt-3 space-y-2 text-sm">
            {(["PUBLIC", "PRIVATE"] as const).map((value) => (
              <label
                key={value}
                className="flex cursor-pointer items-center gap-3 rounded-xl border border-border bg-background px-3 py-2.5"
              >
                <input
                  type="radio"
                  name="visibility"
                  value={value}
                  defaultChecked={(existing?.visibility ?? "PRIVATE") === value}
                  className="accent-[var(--accent)]"
                />
                {value === "PUBLIC" ? dict.common.public : dict.common.private}
              </label>
            ))}
          </div>
        </div>

        <div className="card p-5">
          <p className="text-xs font-semibold uppercase tracking-wide text-muted">
            {dict.exercise.tags}
          </p>
          <div className="mt-3 space-y-4">
            {grouped.map((group) => (
              <div key={group.kind}>
                <p className="mb-1.5 text-[11px] uppercase tracking-wide text-muted">
                  {dict.tags[group.kind.toLowerCase() as "purpose" | "muscle" | "equipment" | "difficulty"]}
                </p>
                <div className="flex flex-wrap gap-1.5">
                  {group.items.map((tag) => (
                    <label
                      key={tag.id}
                      className="inline-flex cursor-pointer items-center gap-1.5 rounded-full border border-border px-2.5 py-1 text-[11px] text-muted has-[:checked]:border-accent/60 has-[:checked]:bg-accent-soft has-[:checked]:text-accent"
                    >
                      <input
                        type="checkbox"
                        name="tags"
                        value={tag.id}
                        defaultChecked={existing?.tagIds.includes(tag.id)}
                        className="sr-only"
                      />
                      {locale === "en" ? tag.nameEn : tag.nameRu}
                    </label>
                  ))}
                </div>
              </div>
            ))}
          </div>
        </div>

        <div ref={errorBox} className="space-y-2">
          {state.error ? (
            <div
              role="alert"
              className="rounded-xl border border-red-500/40 bg-red-500/10 px-3 py-2 text-xs text-red-300"
            >
              <p>{errorText(state.error, dict)}</p>
              {state.error === "VERIFY_REQUIRED" ? (
                <Link
                  href={`/${locale}/verify/sent`}
                  className="mt-1 inline-block underline underline-offset-2"
                >
                  {dict.auth.resend}
                </Link>
              ) : null}
            </div>
          ) : null}
          {attempted && fieldErrors.length ? (
            <div
              role="alert"
              className="rounded-xl border border-red-500/40 bg-red-500/10 px-3 py-2 text-xs text-red-300"
            >
              <p className="font-semibold">{dict.exercise.formErrors}</p>
              <ul className="mt-1 list-disc pl-4">
                {fieldErrors.map((error) => (
                  <li key={error}>{error}</li>
                ))}
              </ul>
            </div>
          ) : null}
        </div>

        <button
          type="submit"
          disabled={pending}
          className="flex w-full items-center justify-center gap-2 rounded-full bg-accent px-5 py-3 text-sm font-semibold text-black transition hover:brightness-110 disabled:opacity-60"
        >
          {pending ? <Loader2 className="size-4 animate-spin" /> : <Save className="size-4" />}
          {dict.exercise.save}
        </button>
        <Link
          href={existing ? `/${locale}/exercises/${existing.id}` : `/${locale}`}
          className="block text-center text-xs text-muted hover:text-foreground"
        >
          {dict.common.cancel}
        </Link>
      </aside>
    </form>
  );
}
