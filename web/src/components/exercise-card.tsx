"use client";

import Link from "next/link";
import { ArrowUpRight, Image as ImageIcon, Sparkles } from "lucide-react";
import { useI18n } from "@/i18n/provider";
import type { ExerciseCardData } from "@/lib/types";
import { Badge, StarDisplay, TagPill } from "@/components/ui";

export function ExerciseCard({ exercise }: { exercise: ExerciseCardData }) {
  const { locale, dict } = useI18n();
  const image = exercise.media[0];
  const href = `/${locale}/exercises/${exercise.id}`;

  return (
    <article className="card group overflow-hidden transition hover:border-accent/40">
      <Link href={href} className="block">
        <div className="relative h-44 overflow-hidden bg-surface-2 sm:h-48">
          {image ? (
            <img
              src={`/api/media/${image.id}`}
              alt=""
              className="size-full object-cover transition duration-500 group-hover:scale-[1.03]"
            />
          ) : (
            <div className="grid size-full place-items-center text-muted">
              <ImageIcon className="size-8" />
            </div>
          )}
          <div className="absolute left-3 top-3 flex gap-2">
            <Badge tone={exercise.visibility === "PUBLIC" ? "public" : "private"}>
              {exercise.visibility === "PUBLIC" ? dict.common.public : dict.common.private}
            </Badge>
            {exercise.status === "HIDDEN" ? <Badge tone="warning">hidden</Badge> : null}
          </div>
        </div>
      </Link>

      <div className="space-y-3 p-4">
        <div className="flex items-start justify-between gap-3">
          <div className="min-w-0">
            <Link href={href}>
              <h3 className="display truncate text-base font-semibold transition group-hover:text-accent">
                {exercise.name}
              </h3>
            </Link>
            <p className="mt-0.5 truncate text-xs text-muted">{exercise.authorName}</p>
          </div>
          <Link
            href={href}
            className="grid size-8 shrink-0 place-items-center rounded-full border border-border text-muted transition hover:border-accent/50 hover:text-accent"
            aria-label={exercise.name}
          >
            <ArrowUpRight className="size-3.5" />
          </Link>
        </div>

        <p className="line-clamp-2 min-h-9 text-sm text-muted">{exercise.description}</p>

        <div className="flex items-center justify-between gap-2">
          <StarDisplay value={exercise.ratingAvg} count={exercise.ratingCount} />
          {exercise.media.length > 1 ? (
            <span className="inline-flex items-center gap-1 text-[11px] text-muted">
              <Sparkles className="size-3" />
              {exercise.media.length} {dict.common.images.toLowerCase()}
            </span>
          ) : null}
        </div>

        <div className="flex flex-wrap gap-1.5">
          {exercise.tags.slice(0, 4).map((tag) => (
            <TagPill key={tag.slug}>
              {locale === "en" ? tag.nameEn : tag.nameRu}
            </TagPill>
          ))}
        </div>
      </div>
    </article>
  );
}
