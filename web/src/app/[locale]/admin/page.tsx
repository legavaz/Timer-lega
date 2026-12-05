import Link from "next/link";
import { redirect } from "next/navigation";
import { ShieldCheck } from "lucide-react";
import { prisma } from "@/lib/prisma";
import { getCurrentUser } from "@/lib/session";
import { getDictionary } from "@/i18n/dictionaries";
import type { Locale } from "@/i18n/config";
import { EmptyState } from "@/components/ui";
import { resolveReportAction, setExerciseStatusAction } from "@/actions/admin";

export default async function AdminPage({
  params,
}: {
  params: Promise<{ locale: string }>;
}) {
  const { locale: rawLocale } = await params;
  const locale = rawLocale as Locale;
  const user = await getCurrentUser();
  if (!user) redirect(`/${locale}/login?next=${encodeURIComponent(`/${locale}/admin`)}`);
  if (user.role !== "ADMIN") redirect(`/${locale}/my`);
  const dict = getDictionary(locale);

  const reports = await prisma.report.findMany({
    where: { status: "OPEN" },
    include: {
      exercise: { select: { id: true, name: true, status: true, reportCount: true } },
      user: { select: { name: true, email: true } },
    },
    orderBy: { createdAt: "desc" },
  });

  return (
    <div className="mx-auto max-w-5xl px-4 pb-16 pt-10 sm:px-6">
      <div className="mb-8 flex items-center gap-3">
        <div className="grid size-11 place-items-center rounded-full bg-accent-soft text-accent">
          <ShieldCheck className="size-5" />
        </div>
        <div>
          <p className="text-[11px] font-semibold uppercase tracking-[0.2em] text-accent">
            {dict.nav.admin}
          </p>
          <h1 className="display text-2xl font-semibold">{dict.admin.title}</h1>
        </div>
      </div>

      {!reports.length ? (
        <EmptyState title={dict.admin.empty} text={dict.admin.empty} />
      ) : (
        <div className="space-y-4">
          {reports.map((report) => (
            <div key={report.id} className="card p-5">
              <div className="flex flex-wrap items-start justify-between gap-3">
                <div>
                  <Link
                    href={`/${locale}/exercises/${report.exercise.id}`}
                    className="display text-lg font-semibold hover:text-accent"
                  >
                    {report.exercise.name}
                  </Link>
                  <p className="mt-1 text-xs text-muted">
                    {dict.admin.reporter}: {report.user.name} · {report.user.email}
                  </p>
                </div>
                <span className="rounded-full border border-accent/40 bg-accent-soft px-2.5 py-1 text-[10px] font-semibold uppercase text-accent">
                  {report.exercise.reportCount} reports
                </span>
              </div>
              <div className="mt-4 rounded-xl border border-border bg-background p-3 text-sm">
                <p className="text-xs uppercase tracking-wide text-muted">{dict.admin.reason}</p>
                <p className="mt-1">{report.reason}</p>
                {report.comment ? <p className="mt-2 text-muted">{report.comment}</p> : null}
              </div>
              <div className="mt-4 flex flex-wrap gap-2">
                <form action={resolveReportAction}>
                  <input type="hidden" name="reportId" value={report.id} />
                  <input type="hidden" name="decision" value="RESOLVED" />
                  <button className="rounded-full border border-border px-3 py-2 text-xs text-muted hover:text-foreground">
                    {dict.admin.resolve}
                  </button>
                </form>
                <form action={resolveReportAction}>
                  <input type="hidden" name="reportId" value={report.id} />
                  <input type="hidden" name="decision" value="DISMISSED" />
                  <button className="rounded-full border border-border px-3 py-2 text-xs text-muted hover:text-foreground">
                    {dict.admin.dismiss}
                  </button>
                </form>
                {report.exercise.status === "HIDDEN" ? (
                  <form action={setExerciseStatusAction}>
                    <input type="hidden" name="exerciseId" value={report.exercise.id} />
                    <input type="hidden" name="status" value="ACTIVE" />
                    <button className="rounded-full border border-success/40 px-3 py-2 text-xs text-success">
                      {dict.admin.restore}
                    </button>
                  </form>
                ) : (
                  <form action={setExerciseStatusAction}>
                    <input type="hidden" name="exerciseId" value={report.exercise.id} />
                    <input type="hidden" name="status" value="HIDDEN" />
                    <button className="rounded-full border border-accent/40 px-3 py-2 text-xs text-accent">
                      {locale === "en" ? "Hide" : "Скрыть"}
                    </button>
                  </form>
                )}
                <form action={setExerciseStatusAction}>
                  <input type="hidden" name="exerciseId" value={report.exercise.id} />
                  <input type="hidden" name="status" value="REMOVED" />
                  <button className="rounded-full bg-accent px-3 py-2 text-xs font-semibold text-black">
                    {dict.admin.remove}
                  </button>
                </form>
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
