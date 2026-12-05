import Link from "next/link";
import { notFound, redirect } from "next/navigation";
import { ArrowLeft, Download, FileArchive } from "lucide-react";
import { prisma } from "@/lib/prisma";
import { getCurrentUser } from "@/lib/session";
import { getDictionary } from "@/i18n/dictionaries";
import type { Locale } from "@/i18n/config";
import { packageSize, roundMediaSize } from "@/lib/package";
import { formatBytes, formatSeconds, totalDuration } from "@/lib/format";
import { Badge, TagPill } from "@/components/ui";

export default async function ProgramPage({
  params,
}: {
  params: Promise<{ locale: string; id: string }>;
}) {
  const { locale: rawLocale, id } = await params;
  const locale = rawLocale as Locale;
  const user = await getCurrentUser();
  if (!user) redirect(`/${locale}/login?next=${encodeURIComponent(`/${locale}/programs/${id}`)}`);
  const dict = getDictionary(locale);

  const program = await prisma.program.findUnique({
    where: { id },
    include: {
      items: {
        orderBy: { round: "asc" },
        include: {
          exercise: {
            include: {
              media: { orderBy: { sortOrder: "asc" } },
              tags: { include: { tag: true } },
            },
          },
        },
      },
    },
  });

  if (!program) notFound();
  if (program.authorId !== user.id && user.role !== "ADMIN") notFound();

  const total = packageSize(program);
  const duration = totalDuration(program.prepareSec, program.workSec, program.restSec, program.rounds);

  return (
    <div className="mx-auto max-w-5xl px-4 pb-16 pt-8 sm:px-6">
      <Link
        href={`/${locale}/my`}
        className="mb-6 inline-flex items-center gap-2 text-sm text-muted hover:text-foreground"
      >
        <ArrowLeft className="size-4" />
        {dict.common.back}
      </Link>

      <div className="card overflow-hidden">
        <div className="flex flex-wrap items-start justify-between gap-4 border-b border-border p-5 sm:p-6">
          <div>
            <p className="text-[11px] font-semibold uppercase tracking-[0.2em] text-accent">
              {dict.program.preview}
            </p>
            <h1 className="display mt-1 text-3xl font-semibold">{program.name}</h1>
            <p className="mt-2 text-sm text-muted">
              {program.workSec} / {program.restSec} × {program.rounds} · {formatSeconds(duration)}
            </p>
          </div>
          <a
            href={`/api/programs/${program.id}/export`}
            className="inline-flex items-center gap-2 rounded-full bg-accent px-4 py-2.5 text-sm font-semibold text-black transition hover:brightness-110"
          >
            <Download className="size-4" />
            {dict.common.export}
          </a>
        </div>

        <div className="flex flex-wrap items-center gap-3 border-b border-border px-5 py-3 text-xs text-muted sm:px-6">
          <span className="inline-flex items-center gap-1.5">
            <FileArchive className="size-4" />
            .timerprog
          </span>
          <Badge tone={total > 10 * 1024 * 1024 ? "warning" : "public"}>
            {formatBytes(total)} / 10 MB
          </Badge>
          <span>{dict.program.exportHint}</span>
        </div>

        <div className="divide-y divide-border">
          {program.items.map((round) => {
            const size = roundMediaSize(round);
            const over = size > 1024 * 1024;
            return (
              <div key={round.id} className="flex flex-col gap-3 p-4 sm:flex-row sm:items-center sm:p-5">
                <span className="display w-16 text-sm font-semibold text-muted">
                  {String(round.round).padStart(2, "0")}
                </span>
                <div className="flex min-w-0 flex-1 items-center gap-3">
                  {round.exercise.media[0] ? (
                    <img
                      src={`/api/media/${round.exercise.media[0].id}`}
                      alt=""
                      className="size-14 rounded-xl border border-border object-cover"
                    />
                  ) : (
                    <div className="grid size-14 place-items-center rounded-xl border border-border bg-surface-2 text-[9px] text-muted">
                      no media
                    </div>
                  )}
                  <div className="min-w-0">
                    <Link
                      href={`/${locale}/exercises/${round.exercise.id}`}
                      className="block truncate text-sm font-medium hover:text-accent"
                    >
                      {round.exercise.name}
                    </Link>
                    <div className="mt-1 flex flex-wrap gap-1">
                      {round.exercise.tags.slice(0, 3).map(({ tag }) => (
                        <TagPill key={tag.id}>
                          {locale === "en" ? tag.nameEn : tag.nameRu}
                        </TagPill>
                      ))}
                    </div>
                  </div>
                </div>
                <span className={`text-xs ${over ? "text-accent" : "text-muted"}`}>
                  {formatBytes(size)} / 1 MB
                </span>
              </div>
            );
          })}
        </div>
      </div>
    </div>
  );
}
