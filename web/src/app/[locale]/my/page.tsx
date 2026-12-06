import Link from "next/link";
import { redirect } from "next/navigation";
import { Pencil, Plus, Shield } from "lucide-react";
import { getCurrentUser } from "@/lib/session";
import { listMyExercises } from "@/lib/exercises";
import { prisma } from "@/lib/prisma";
import { formatBytes, exercisesCount } from "@/lib/format";
import {
  EXERCISE_MEDIA_LIMIT,
  GLOBAL_STORAGE_LIMIT,
  PROGRAM_PACKAGE_LIMIT,
  USER_STORAGE_LIMIT,
  getGlobalStorageUsage,
  getUserMediaBytes,
} from "@/lib/quota";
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
  const [exercises, programs, userMediaBytes, globalStorage] = await Promise.all([
    listMyExercises(user.id),
    prisma.program.findMany({
      where: { authorId: user.id },
      include: { _count: { select: { items: true } } },
      orderBy: { updatedAt: "desc" },
    }),
    getUserMediaBytes(user.id),
    getGlobalStorageUsage(),
  ]);

  const userPercent = Math.min(100, (userMediaBytes / USER_STORAGE_LIMIT) * 100);
  const userBar =
    userPercent >= 90 ? "bg-accent" : userPercent >= 70 ? "bg-yellow-500" : "bg-success";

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

      <section id="storage" className="card mt-8 p-5">
        <div className="flex flex-wrap items-end justify-between gap-3">
          <div>
            <p className="text-[11px] font-semibold uppercase tracking-[0.18em] text-accent">
              {dict.my.storage.title}
            </p>
            <p className="mt-1 text-xs text-muted">
              {dict.my.storage.userLimit}: {formatBytes(USER_STORAGE_LIMIT)}
            </p>
          </div>
          <p className="display text-2xl font-semibold">
            {formatBytes(userMediaBytes)}{" "}
            <span className="text-sm font-normal text-muted">
              / {formatBytes(USER_STORAGE_LIMIT)}
            </span>
          </p>
        </div>

        <div className="mt-4 h-2 overflow-hidden rounded-full bg-surface-2">
          <div
            className={`h-full rounded-full ${userBar}`}
            style={{ width: `${Math.max(userPercent, userMediaBytes > 0 ? 2 : 0)}%` }}
          />
        </div>
        <div className="mt-2 flex flex-wrap justify-between gap-2 text-[11px] text-muted">
          <span>{userPercent.toFixed(1)}%</span>
          <span>
            {dict.my.storage.remaining}:{" "}
            {formatBytes(Math.max(0, USER_STORAGE_LIMIT - userMediaBytes))}
          </span>
        </div>

        <dl className="mt-4 grid gap-2 text-xs text-muted sm:grid-cols-2">
          <div>
            <dt className="text-[10px] uppercase tracking-wide">{dict.my.storage.perExercise}</dt>
            <dd className="mt-0.5 text-foreground">{formatBytes(EXERCISE_MEDIA_LIMIT)}</dd>
          </div>
          <div>
            <dt className="text-[10px] uppercase tracking-wide">{dict.my.storage.perProgram}</dt>
            <dd className="mt-0.5 text-foreground">{formatBytes(PROGRAM_PACKAGE_LIMIT)}</dd>
          </div>
          <div>
            <dt className="text-[10px] uppercase tracking-wide">{dict.my.storage.globalLimit}</dt>
            <dd className="mt-0.5 text-foreground">
              {formatBytes(GLOBAL_STORAGE_LIMIT)} · {formatBytes(globalStorage.usedBytes)} (
              {globalStorage.percent.toFixed(1)}%)
            </dd>
          </div>
          <div>
            <dt className="text-[10px] uppercase tracking-wide">{dict.my.storage.userLimit}</dt>
            <dd className="mt-0.5 text-foreground">{formatBytes(USER_STORAGE_LIMIT)}</dd>
          </div>
        </dl>

        <p className="mt-3 text-[11px] text-muted">{dict.my.storage.note}</p>
      </section>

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
              <div
                key={program.id}
                className="card flex items-center justify-between gap-3 p-4 transition hover:border-accent/40"
              >
                <Link
                  href={`/${locale}/programs/${program.id}`}
                  className="min-w-0 flex-1"
                >
                  <p className="display text-base font-semibold">{program.name}</p>
                  <p className="mt-1 text-xs text-muted">
                    {program._count.items} {exercisesCount(locale, program._count.items)} ·{" "}
                    {program.workSec}/{program.restSec}
                  </p>
                </Link>
                <Link
                  href={`/${locale}/programs/${program.id}/edit`}
                  aria-label={dict.common.edit}
                  className="grid size-9 place-items-center rounded-full border border-border text-muted transition hover:text-foreground"
                >
                  <Pencil className="size-4" />
                </Link>
              </div>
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
