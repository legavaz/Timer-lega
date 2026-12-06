import Link from "next/link";
import { notFound } from "next/navigation";
import { ArrowLeft, CalendarDays, Pencil, Trash2, UserRound } from "lucide-react";
import { getExercise } from "@/lib/exercises";
import { getCurrentUser } from "@/lib/session";
import { getDictionary } from "@/i18n/dictionaries";
import type { Locale } from "@/i18n/config";
import { prisma } from "@/lib/prisma";
import { Badge, StarDisplay, TagPill } from "@/components/ui";
import { ExerciseGallery } from "@/components/exercise-gallery";
import { RatingForm, ReportForm } from "@/components/interaction-forms";
import { deleteExerciseAction } from "@/actions/interactions";

export default async function ExercisePage({
  params,
  searchParams,
}: {
  params: Promise<{ locale: string; id: string }>;
  searchParams: Promise<{ error?: string }>;
}) {
  const { locale: rawLocale, id } = await params;
  const { error } = await searchParams;
  const locale = rawLocale as Locale;
  const dict = getDictionary(locale);
  const user = await getCurrentUser();
  const exercise = await getExercise(id, user ? { id: user.id, role: user.role } : null);
  if (!exercise) notFound();

  const isOwner = user?.id === exercise.authorId;
  const isAdmin = user?.role === "ADMIN";
  const existingRating = user
    ? await prisma.rating.findUnique({
        where: { exerciseId_userId: { exerciseId: id, userId: user.id } },
        select: { stars: true },
      })
    : null;

  const canRate = Boolean(
    user?.emailVerified &&
      exercise.visibility === "PUBLIC" &&
      exercise.status === "ACTIVE" &&
      !isOwner,
  );

  return (
    <div className="mx-auto max-w-6xl px-4 pb-16 pt-8 sm:px-6">
      <Link
        href={`/${locale}`}
        className="mb-6 inline-flex items-center gap-2 text-sm text-muted transition hover:text-foreground"
      >
        <ArrowLeft className="size-4" />
        {dict.common.back}
      </Link>

      {error === "inUse" ? (
        <div className="mb-6 rounded-2xl border border-accent/30 bg-accent-soft px-4 py-3 text-sm text-accent">
          {dict.exercise.inUse}
        </div>
      ) : null}

      <div className="grid gap-8 lg:grid-cols-[1.25fr_0.75fr]">
        <div className="space-y-5">
          <ExerciseGallery media={exercise.mediaAll} name={exercise.name} />
          <div className="card p-5 sm:p-6">
            <div className="mb-3 flex flex-wrap items-center gap-2">
              <Badge tone={exercise.visibility === "PUBLIC" ? "public" : "private"}>
                {exercise.visibility === "PUBLIC" ? dict.common.public : dict.common.private}
              </Badge>
              {exercise.status === "HIDDEN" ? <Badge tone="warning">hidden</Badge> : null}
              {exercise.editedAt ? (
                <span className="text-[11px] text-muted">
                  {dict.common.edited} · {exercise.editedAt.toLocaleDateString(locale === "en" ? "en-GB" : "ru-RU")}
                </span>
              ) : null}
            </div>
            <h1 className="display text-3xl font-semibold leading-tight">{exercise.name}</h1>
            <p className="mt-3 whitespace-pre-line text-sm leading-relaxed text-muted">
              {exercise.description}
            </p>
            <div className="mt-5 flex flex-wrap gap-2">
              {exercise.tagsAll.map((tag) => (
                <TagPill key={tag.id} href={`/${locale}?tag=${encodeURIComponent(tag.slug)}`}>
                  {locale === "en" ? tag.nameEn : tag.nameRu}
                </TagPill>
              ))}
            </div>
          </div>
        </div>

        <aside className="space-y-4">
          <div className="card p-5">
            <div className="flex items-center justify-between gap-3">
              <StarDisplay value={exercise.ratingAvg} count={exercise.ratingCount} />
              {exercise.visibility === "PUBLIC" && !isOwner ? (
                <ReportForm exerciseId={exercise.id} />
              ) : null}
            </div>
            <div className="mt-4 border-t border-border pt-4">
              <RatingForm
                exerciseId={exercise.id}
                initialStars={existingRating?.stars ?? 0}
                canRate={canRate}
              />
              {!user ? (
                <Link
                  href={`/${locale}/login`}
                  className="text-xs text-accent underline-offset-4 hover:underline"
                >
                  {dict.auth.login} → {dict.exercise.ratingTitle.toLowerCase()}
                </Link>
              ) : !user.emailVerified && !isOwner ? (
                <p className="text-xs text-accent">{dict.exercise.notVerified}</p>
              ) : null}
            </div>
          </div>

          <div className="card p-5 text-sm">
            <div className="flex items-center gap-3">
              <div className="grid size-10 place-items-center rounded-full bg-surface-2 text-accent">
                <UserRound className="size-4" />
              </div>
              <div>
                <p className="text-[11px] uppercase tracking-wide text-muted">
                  {dict.exercise.author}
                </p>
                <p className="font-medium">{exercise.authorName}</p>
              </div>
            </div>
            <div className="mt-4 flex items-center gap-2 text-xs text-muted">
              <CalendarDays className="size-3.5" />
              {new Date().getFullYear()}
            </div>
          </div>

          {isOwner || isAdmin ? (
            <div className="card flex gap-2 p-3">
              <Link
                href={`/${locale}/exercises/${exercise.id}/edit`}
                className="flex flex-1 items-center justify-center gap-2 rounded-xl border border-border py-2.5 text-sm transition hover:border-accent/40"
              >
                <Pencil className="size-4" />
                {dict.common.edit}
              </Link>
              <form action={deleteExerciseAction} className="flex-1">
                <input type="hidden" name="exerciseId" value={exercise.id} />
                <input type="hidden" name="locale" value={locale} />
                <button
                  type="submit"
                  className="flex w-full items-center justify-center gap-2 rounded-xl border border-border py-2.5 text-sm text-muted transition hover:border-accent/40 hover:text-accent"
                >
                  <Trash2 className="size-4" />
                  {dict.common.delete}
                </button>
              </form>
            </div>
          ) : null}
        </aside>
      </div>
    </div>
  );
}
