"use client";

import { useActionState, useState } from "react";
import Link from "next/link";
import { ImagePlus, Loader2, Save } from "lucide-react";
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
  freeTags?: string;
} | null;

function errorText(code: string | undefined, dict: ReturnType<typeof useI18n>["dict"]) {
  if (!code) return "";
  const map: Record<string, string> = {
    VERIFY_REQUIRED: dict.errors.verifyRequired,
    INVALID: dict.errors.invalid,
    PROFANITY: dict.errors.profanity,
    FILE_TYPE: dict.errors.fileType,
    MEDIA_LIMIT: dict.errors.mediaLimit,
    NOT_FOUND: dict.errors.notFound,
    GENERIC: dict.errors.generic,
  };
  return map[code] ?? dict.errors.generic;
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
  const [state, action, pending] = useActionState<ExerciseFormState, FormData>(
    saveExerciseAction,
    {},
  );
  const initialMode = existing?.media.some((media) => media.kind === "GIF") ? "gif" : "images";
  const [mode, setMode] = useState<"images" | "gif">(initialMode);
  const [newGif, setNewGif] = useState(false);

  const grouped = ["PURPOSE", "MUSCLE", "EQUIPMENT", "DIFFICULTY"].map((kind) => ({
    kind,
    items: tags.filter((tag) => tag.kind === kind),
  }));

  return (
    <form action={action} className="grid gap-6 lg:grid-cols-[1.3fr_0.7fr]">
      <input type="hidden" name="locale" value={locale} />
      {existing ? <input type="hidden" name="id" value={existing.id} /> : null}

      <div className="space-y-5">
        <div className="card space-y-4 p-5">
          <label className="block text-xs font-semibold uppercase tracking-wide text-muted">
            {dict.exercise.name}
            <input
              name="name"
              defaultValue={existing?.name}
              required
              maxLength={80}
              className="mt-2 h-12 w-full rounded-xl border border-border bg-background px-4 text-base text-foreground outline-none focus:border-accent/60"
            />
          </label>
          <label className="block text-xs font-semibold uppercase tracking-wide text-muted">
            {dict.exercise.description}
            <textarea
              name="description"
              defaultValue={existing?.description}
              required
              rows={6}
              maxLength={2000}
              className="mt-2 w-full rounded-xl border border-border bg-background p-4 text-sm leading-relaxed text-foreground outline-none focus:border-accent/60"
            />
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
              <label className="flex cursor-pointer items-center justify-center gap-2 rounded-xl border border-dashed border-border bg-background px-4 py-8 text-sm text-muted transition hover:border-accent/50 hover:text-foreground">
                <ImagePlus className="size-4" />
                {dict.exercise.addImages}
                <input
                  type="file"
                  name="images"
                  multiple
                  accept="image/jpeg,image/png,image/webp"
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
                    <img
                      src={`/api/media/${media.id}`}
                      alt=""
                      className="size-16 rounded-lg object-cover"
                    />
                    <span className="text-xs text-muted">{formatBytes(media.size)}</span>
                    {!newGif ? <input type="hidden" name="keepMedia" value={media.id} /> : null}
                  </div>
                ))}
              <label className="flex cursor-pointer items-center justify-center gap-2 rounded-xl border border-dashed border-border bg-background px-4 py-8 text-sm text-muted transition hover:border-accent/50 hover:text-foreground">
                <ImagePlus className="size-4" />
                {dict.exercise.addGif}
                <input
                  type="file"
                  name="gif"
                  accept="image/gif"
                  onChange={(event) => setNewGif(Boolean(event.target.files?.length))}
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
            <label className="block text-[11px] uppercase tracking-wide text-muted">
              {dict.exercise.freeTags}
              <input
                name="freeTags"
                defaultValue={existing?.freeTags}
                placeholder={dict.exercise.freeTagsHint}
                className="mt-1.5 h-10 w-full rounded-xl border border-border bg-background px-3 text-sm normal-case tracking-normal text-foreground outline-none focus:border-accent/60"
              />
            </label>
          </div>
        </div>

        {state.error ? (
          <p className="rounded-xl border border-accent/30 bg-accent-soft px-3 py-2 text-xs text-accent">
            {errorText(state.error, dict)}
          </p>
        ) : null}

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
