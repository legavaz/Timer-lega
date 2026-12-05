import Link from "next/link";
import { ArrowRight, Plus, Search } from "lucide-react";
import { getDictionary } from "@/i18n/dictionaries";
import type { Locale } from "@/i18n/config";
import { listPublicExercises, getAllTags, type ExerciseSort } from "@/lib/exercises";
import { ExerciseCard } from "@/components/exercise-card";
import { EmptyState, SectionHeading, TagPill } from "@/components/ui";
import { prisma } from "@/lib/prisma";
import { getCurrentUser } from "@/lib/session";

export default async function HomePage({
  params,
  searchParams,
}: {
  params: Promise<{ locale: string }>;
  searchParams: Promise<{ q?: string; tag?: string; sort?: string }>;
}) {
  const { locale: rawLocale } = await params;
  const locale = rawLocale as Locale;
  const dict = getDictionary(locale);
  const query = await searchParams;
  const q = query.q?.trim() || "";
  const tag = query.tag || "";
  const sort: ExerciseSort =
    query.sort === "new" ? "new" : query.sort === "popular" ? "popular" : "rating";

  const [exercises, tags, total, user] = await Promise.all([
    listPublicExercises({ q, tag, sort, take: 30 }),
    getAllTags(),
    prisma.exercise.count({ where: { visibility: "PUBLIC", status: "ACTIVE" } }),
    getCurrentUser(),
  ]);

  const hrefWith = (next: Record<string, string | undefined>) => {
    const params = new URLSearchParams();
    const merged = { q, tag, sort, ...next };
    for (const [key, value] of Object.entries(merged)) {
      if (value) params.set(key, value);
    }
    const suffix = params.toString();
    return `/${locale}${suffix ? `?${suffix}` : ""}`;
  };

  const grouped = {
    PURPOSE: tags.filter((item) => item.kind === "PURPOSE"),
    MUSCLE: tags.filter((item) => item.kind === "MUSCLE"),
    EQUIPMENT: tags.filter((item) => item.kind === "EQUIPMENT"),
  };

  return (
    <div className="mx-auto max-w-6xl px-4 pb-16 pt-10 sm:px-6 sm:pt-16">
      <section className="relative overflow-hidden rounded-[2rem] border border-border bg-surface/70 px-6 py-10 sm:px-10 sm:py-14">
        <div className="pointer-events-none absolute -right-24 -top-24 size-72 rounded-full bg-accent/15 blur-3xl" />
        <div className="pointer-events-none absolute -bottom-32 left-1/3 size-72 rounded-full bg-success/10 blur-3xl" />
        <div className="relative max-w-3xl">
          <p className="mb-3 text-[11px] font-semibold uppercase tracking-[0.22em] text-accent">
            {dict.home.eyebrow}
          </p>
          <h1 className="display text-3xl leading-[1.05] font-semibold sm:text-5xl">
            {dict.home.title}
          </h1>
          <p className="mt-4 max-w-2xl text-sm leading-relaxed text-muted sm:text-base">
            {dict.home.subtitle}
          </p>
          <div className="mt-7 flex flex-wrap gap-3">
            <Link
              href={`/${locale}/exercises/new`}
              className="inline-flex items-center gap-2 rounded-full bg-accent px-5 py-3 text-sm font-semibold text-black transition hover:brightness-110"
            >
              <Plus className="size-4" />
              {dict.home.cta}
            </Link>
            <a
              href="#library"
              className="inline-flex items-center gap-2 rounded-full border border-border px-5 py-3 text-sm text-muted transition hover:border-accent/40 hover:text-foreground"
            >
              {dict.home.browse}
              <ArrowRight className="size-4" />
            </a>
          </div>
          <div className="mt-8 flex flex-wrap gap-x-6 gap-y-2 text-xs text-muted">
            <span>
              <strong className="mr-1 text-foreground">{total}</strong>
              {locale === "en" ? "public exercises" : "публичных упражнений"}
            </span>
            <span>
              <strong className="mr-1 text-foreground">1–5</strong>
              {locale === "en" ? "star ratings" : "оценки звёздами"}
            </span>
            <span>
              <strong className="mr-1 text-foreground">.timerprog</strong>
              {locale === "en" ? "export to app" : "экспорт в приложение"}
            </span>
          </div>
        </div>
      </section>

      {user && !user.emailVerified ? (
        <div className="mt-5 rounded-2xl border border-accent/30 bg-accent-soft px-4 py-3 text-sm text-accent">
          {dict.auth.verifyBanner}
        </div>
      ) : null}

      <section id="library" className="mt-12 scroll-mt-24">
        <SectionHeading eyebrow={dict.home.filters} title={dict.nav.home} />

        <div className="mb-5 flex flex-col gap-4 rounded-2xl border border-border bg-surface/60 p-4 sm:flex-row sm:items-center">
          <form action={`/${locale}`} className="flex min-w-0 flex-1 items-center gap-2">
            <div className="relative min-w-0 flex-1">
              <Search className="pointer-events-none absolute left-3 top-1/2 size-4 -translate-y-1/2 text-muted" />
              <input
                name="q"
                defaultValue={q}
                placeholder={dict.home.searchPlaceholder}
                className="h-11 w-full rounded-full border border-border bg-background pl-10 pr-4 text-sm outline-none transition focus:border-accent/60"
              />
            </div>
            {tag ? <input type="hidden" name="tag" value={tag} /> : null}
            {sort !== "rating" ? <input type="hidden" name="sort" value={sort} /> : null}
            <button className="rounded-full border border-border px-4 py-2.5 text-sm text-muted transition hover:text-foreground">
              {dict.common.search}
            </button>
          </form>

          <div className="flex items-center gap-1 rounded-full border border-border bg-background p-1 text-xs">
            {([
              ["rating", dict.home.topRated],
              ["new", dict.home.latest],
              ["popular", dict.home.popular],
            ] as const).map(([value, label]) => (
              <Link
                key={value}
                href={hrefWith({ sort: value })}
                className={`rounded-full px-3 py-1.5 transition ${
                  sort === value ? "bg-surface-2 text-foreground" : "text-muted hover:text-foreground"
                }`}
              >
                {label}
              </Link>
            ))}
          </div>
        </div>

        <div className="mb-6 space-y-3">
          {Object.entries(grouped).map(([kind, items]) => (
            <div key={kind} className="flex flex-wrap items-center gap-2">
              <span className="w-28 shrink-0 text-[11px] font-semibold uppercase tracking-wide text-muted">
                {dict.tags[kind.toLowerCase() as "purpose" | "muscle" | "equipment"]}
              </span>
              <TagPill href={hrefWith({ tag: undefined })} active={!tag}>
                {dict.common.all}
              </TagPill>
              {items.map((item) => (
                <TagPill
                  key={item.slug}
                  href={hrefWith({ tag: item.slug })}
                  active={tag === item.slug}
                >
                  {locale === "en" ? item.nameEn : item.nameRu}
                </TagPill>
              ))}
            </div>
          ))}
        </div>

        {exercises.length ? (
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
            {exercises.map((exercise) => (
              <ExerciseCard key={exercise.id} exercise={exercise} />
            ))}
          </div>
        ) : (
          <EmptyState
            title={dict.home.empty}
            text={
              locale === "en"
                ? "Change filters or create the first public exercise."
                : "Измените фильтры или создайте первое публичное упражнение."
            }
            action={
              <Link
                href={`/${locale}/exercises/new`}
                className="inline-flex items-center gap-2 rounded-full bg-accent px-4 py-2.5 text-sm font-semibold text-black"
              >
                <Plus className="size-4" />
                {dict.home.cta}
              </Link>
            }
          />
        )}
      </section>
    </div>
  );
}
