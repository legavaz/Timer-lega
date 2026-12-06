import { redirect } from "next/navigation";
import { getMyExerciseOptions } from "@/lib/exercises";
import { getCurrentUser } from "@/lib/session";
import { getDictionary } from "@/i18n/dictionaries";
import type { Locale } from "@/i18n/config";
import { ProgramForm } from "@/components/program-form";

export default async function NewProgramPage({
  params,
}: {
  params: Promise<{ locale: string }>;
}) {
  const { locale: rawLocale } = await params;
  const locale = rawLocale as Locale;
  const user = await getCurrentUser();
  if (!user) redirect(`/${locale}/login?next=${encodeURIComponent(`/${locale}/programs/new`)}`);
  const dict = getDictionary(locale);
  const exercises = await getMyExerciseOptions(user.id);

  return (
    <div className="mx-auto max-w-4xl px-4 pb-16 pt-8 sm:px-6">
      <div className="mb-6">
        <p className="text-[11px] font-semibold uppercase tracking-[0.2em] text-accent">
          {dict.nav.newProgram}
        </p>
        <h1 className="display mt-1 text-3xl font-semibold">{dict.program.newTitle}</h1>
        <p className="mt-2 text-sm text-muted">{dict.program.exportHint}</p>
      </div>
      <ProgramForm
        locale={locale}
        initial={null}
        exercises={exercises.map((exercise) => ({
          id: exercise.id,
          name: exercise.name,
          visibility: exercise.visibility,
          mediaSize: exercise.media.reduce((sum, media) => sum + media.size, 0),
          mediaCount: exercise.media.length,
          firstMediaId: exercise.media[0]?.id ?? null,
        }))}
      />
    </div>
  );
}
