import { redirect } from "next/navigation";
import { getAllTags } from "@/lib/exercises";
import { getCurrentUser } from "@/lib/session";
import { getDictionary } from "@/i18n/dictionaries";
import type { Locale } from "@/i18n/config";
import { ExerciseForm } from "@/components/exercise-form";

export default async function NewExercisePage({
  params,
}: {
  params: Promise<{ locale: string }>;
}) {
  const { locale: rawLocale } = await params;
  const locale = rawLocale as Locale;
  const user = await getCurrentUser();
  if (!user) redirect(`/${locale}/login?next=${encodeURIComponent(`/${locale}/exercises/new`)}`);
  const dict = getDictionary(locale);
  const tags = await getAllTags();

  return (
    <div className="mx-auto max-w-6xl px-4 pb-16 pt-8 sm:px-6">
      <div className="mb-6">
        <p className="text-[11px] font-semibold uppercase tracking-[0.2em] text-accent">
          {dict.nav.newExercise}
        </p>
        <h1 className="display mt-1 text-3xl font-semibold">{dict.exercise.newTitle}</h1>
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
        existing={null}
      />
    </div>
  );
}
