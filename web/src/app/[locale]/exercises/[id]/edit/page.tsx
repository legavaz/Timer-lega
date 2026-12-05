import { notFound, redirect } from "next/navigation";
import { getAllTags, getExerciseForEdit } from "@/lib/exercises";
import { getCurrentUser } from "@/lib/session";
import { getDictionary } from "@/i18n/dictionaries";
import type { Locale } from "@/i18n/config";
import { ExerciseForm } from "@/components/exercise-form";

export default async function EditExercisePage({
  params,
}: {
  params: Promise<{ locale: string; id: string }>;
}) {
  const { locale: rawLocale, id } = await params;
  const locale = rawLocale as Locale;
  const user = await getCurrentUser();
  if (!user) redirect(`/${locale}/login?next=${encodeURIComponent(`/${locale}/exercises/${id}/edit`)}`);

  const [exercise, tags] = await Promise.all([getExerciseForEdit(id, user.id), getAllTags()]);
  if (!exercise) notFound();
  const dict = getDictionary(locale);

  return (
    <div className="mx-auto max-w-6xl px-4 pb-16 pt-8 sm:px-6">
      <div className="mb-6">
        <p className="text-[11px] font-semibold uppercase tracking-[0.2em] text-accent">
          {dict.common.edit}
        </p>
        <h1 className="display mt-1 text-3xl font-semibold">{dict.exercise.editTitle}</h1>
      </div>
      <ExerciseForm
        locale={locale}
        tags={tags.map((tag) => ({
          id: tag.id,
          slug: tag.slug,
          kind: tag.kind,
          nameRu: tag.nameRu,
          nameEn: tag.nameEn,
        }))}
        existing={{
          id: exercise.id,
          name: exercise.name,
          description: exercise.description,
          visibility: exercise.visibility,
          media: exercise.media.map((media) => ({
            id: media.id,
            kind: media.kind,
            mime: media.mime,
            size: media.size,
          })),
          tagIds: exercise.tags.map(({ tag }) => tag.id),
          freeTags: exercise.tags
            .filter(({ tag }) => tag.kind === "FREE")
            .map(({ tag }) => tag.nameRu)
            .join(", "),
        }}
      />
    </div>
  );
}
