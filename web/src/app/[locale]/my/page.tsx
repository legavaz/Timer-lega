import Link from "next/link";
import { redirect } from "next/navigation";
import { Plus, Settings2, Shield } from "lucide-react";
import { getCurrentUser } from "@/lib/session";
import { listMyExercises } from "@/lib/exercises";
import { prisma } from "@/lib/prisma";
import { getDictionary } from "@/i18n/dictionaries";
import type { Locale } from "@/i18n/config";
import { ExerciseCard } from "@/components/exercise-card";
import { EmptyState, SectionHeading } from "@/components/ui";

export default async function MyPage({
  params,
}: {
  params: Promise<{ locale: string }>;
}) {
  const { locale: rawLocale } = await params;
  const locale = rawLocale as Locale;
  const user = await getCurrentUser();
  if (!user) redirect(`/${locale}/login?next=${encodeURIComponent(`/${locale}/my`)}`);
  const dict = getDictionary(locale);
  const [exercises, programs] = await Promise.all([
    listMyExercises(user.id),
    prisma.program.findMany({
      where: { authorId: user.id },
      include: { _count: { select: { items: true } } },
      orderBy: { updatedAt: "desc" },
    }),
  ]);

  return (
    <div className="mx-auto max-w-6xl px-4 pb-16 pt-10 sm:px-6">
      <div className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <p className="text-[11px] font-semibold uppercase tracking-[0.2em] text-accent">
            {dict.my.title}
          </p>
          <h1 className="display mt-1 text-3xl font-semibold">{user.name}</h1>
          <p className="mt-1 text-sm text-muted">{user.email}</p>
        </div>
        <div className="flex gap-2">
          {user.role === "ADMIN" ? (
            <Link
              href={`/${locale}/admin`}
              className="inline-flex items-center gap-2 rounded-full border border-border px-4 py-2.5 text-sm text-muted hover:text-foreground"
            >
              <Shield className="size-4" />
              {dict.nav.admin}
            </Link>
          ) : null}
          <Link
            href={`/${locale}/exercises/new`}
            className="inline-flex items-center gap-2 rounded-full bg-accent px-4 py-2.5 text-sm font-semibold text-black"
          >
            <Plus className="size-4" />
            {dict.my.newExercise}
          </Link>
        </div>
      </div>

      {!user.emailVerified ? (
        <div className="mt-6 rounded-2xl border border-accent/30 bg-accent-soft px-4 py-3 text-sm text-accent">
          {dict.auth.verifyBanner}
        </div>
      ) : null}

      <section className="mt-10">
        <SectionHeading
          title={dict.my.exercises}
          action={
            <Link href={`/${locale}/exercises/new`} className="text-sm text-accent hover:underline">
              {dict.my.newExercise}
            </Link>
          }
        />
        {exercises.length ? (
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
            {exercises.map((exercise) => (
              <ExerciseCard key={exercise.id} exercise={exercise} />
            ))}
          </div>
        ) : (
          <EmptyState
            title={dict.exercise.noExercises}
            text={dict.exercise.mediaHint}
            action={
              <Link
                href={`/${locale}/exercises/new`}
                className="inline-flex items-center gap-2 rounded-full bg-accent px-4 py-2.5 text-sm font-semibold text-black"
              >
                <Plus className="size-4" />
                {dict.my.newExercise}
              </Link>
            }
          />
        )}
      </section>

      <section className="mt-12">
        <SectionHeading
          title={dict.my.programs}
          action={
            <Link href={`/${locale}/programs/new`} className="text-sm text-accent hover:underline">
              {dict.my.newProgram}
            </Link>
          }
        />
        {programs.length ? (
          <div className="grid gap-3 sm:grid-cols-2">
            {programs.map((program) => (
              <Link
                key={program.id}
                href={`/${locale}/programs/${program.id}`}
                className="card flex items-center justify-between gap-3 p-4 transition hover:border-accent/40"
              >
                <div>
                  <p className="display text-base font-semibold">{program.name}</p>
                  <p className="mt-1 text-xs text-muted">
                    {program._count.items} {dict.program.rounds.toLowerCase()} ·{" "}
                    {program.workSec}/{program.restSec} × {program.rounds}
                  </p>
                </div>
                <Settings2 className="size-4 text-muted" />
              </Link>
            ))}
          </div>
        ) : (
          <EmptyState
            title={dict.program.noPrograms}
            text={dict.program.exportHint}
            action={
              <Link
                href={`/${locale}/programs/new`}
                className="inline-flex items-center gap-2 rounded-full bg-accent px-4 py-2.5 text-sm font-semibold text-black"
              >
                <Plus className="size-4" />
                {dict.my.newProgram}
              </Link>
            }
          />
        )}
      </section>
    </div>
  );
}
