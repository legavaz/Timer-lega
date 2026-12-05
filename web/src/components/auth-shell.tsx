import Link from "next/link";
import type { ReactNode } from "react";

export function AuthShell({
  eyebrow,
  title,
  subtitle,
  children,
  footer,
}: {
  eyebrow?: string;
  title: string;
  subtitle: string;
  children: ReactNode;
  footer?: ReactNode;
}) {
  return (
    <div className="mx-auto flex max-w-md flex-col px-4 py-12 sm:px-6 sm:py-20">
      <Link href="/ru" className="mb-8 flex items-center gap-2 self-start">
        <span className="grid size-9 place-items-center rounded-full bg-accent text-sm font-bold text-black">
          TL
        </span>
        <span className="display text-sm font-semibold">Таймер lega</span>
      </Link>
      <div className="card p-6 sm:p-8">
        {eyebrow ? (
          <p className="mb-2 text-[11px] font-semibold uppercase tracking-[0.2em] text-accent">
            {eyebrow}
          </p>
        ) : null}
        <h1 className="display text-2xl font-semibold">{title}</h1>
        <p className="mt-2 text-sm leading-relaxed text-muted">{subtitle}</p>
        <div className="mt-6">{children}</div>
      </div>
      {footer ? <div className="mt-4 text-center text-xs text-muted">{footer}</div> : null}
    </div>
  );
}
