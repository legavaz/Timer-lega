import Link from "next/link";
import type { ReactNode } from "react";
import { Star } from "lucide-react";

export function TagPill({
  children,
  href,
  active = false,
}: {
  children: ReactNode;
  href?: string;
  active?: boolean;
}) {
  const className = `inline-flex items-center rounded-full border px-2.5 py-1 text-[11px] font-medium transition ${
    active
      ? "border-accent/60 bg-accent-soft text-accent"
      : "border-border bg-surface text-muted hover:border-accent/40 hover:text-foreground"
  }`;
  return href ? (
    <Link href={href} className={className}>
      {children}
    </Link>
  ) : (
    <span className={className}>{children}</span>
  );
}

export function Badge({
  children,
  tone = "neutral",
}: {
  children: ReactNode;
  tone?: "neutral" | "public" | "private" | "warning";
}) {
  const tones = {
    neutral: "border-border bg-surface-2 text-muted",
    public: "border-success/30 bg-success/10 text-success",
    private: "border-border bg-surface-2 text-muted",
    warning: "border-accent/40 bg-accent-soft text-accent",
  };
  return (
    <span className={`inline-flex items-center rounded-full border px-2 py-0.5 text-[10px] font-semibold uppercase tracking-wide ${tones[tone]}`}>
      {children}
    </span>
  );
}

export function StarDisplay({ value, count }: { value: number; count: number }) {
  return (
    <span className="inline-flex items-center gap-1.5 text-xs text-muted">
      <span className="flex items-center gap-0.5 text-accent">
        {[1, 2, 3, 4, 5].map((star) => (
          <Star
            key={star}
            className="size-3.5"
            fill={value >= star - 0.5 ? "currentColor" : "none"}
            strokeWidth={1.6}
          />
        ))}
      </span>
      <span className="font-semibold text-foreground">{value > 0 ? value.toFixed(1) : "—"}</span>
      <span>({count})</span>
    </span>
  );
}

export function EmptyState({
  title,
  text,
  action,
}: {
  title: string;
  text: string;
  action?: ReactNode;
}) {
  return (
    <div className="card flex flex-col items-center justify-center px-6 py-16 text-center">
      <div className="mb-4 grid size-12 place-items-center rounded-full border border-border bg-surface-2 text-accent">
        <Star className="size-5" />
      </div>
      <h3 className="display text-lg font-semibold">{title}</h3>
      <p className="mt-2 max-w-sm text-sm text-muted">{text}</p>
      {action ? <div className="mt-5">{action}</div> : null}
    </div>
  );
}

export function SectionHeading({
  eyebrow,
  title,
  action,
}: {
  eyebrow?: string;
  title: string;
  action?: ReactNode;
}) {
  return (
    <div className="mb-5 flex items-end justify-between gap-4">
      <div>
        {eyebrow ? (
          <p className="mb-4 text-[11px] font-semibold uppercase tracking-[0.18em] text-accent">
            {eyebrow}
          </p>
        ) : null}
        <h2 className="display text-xl font-semibold leading-tight sm:text-2xl">{title}</h2>
      </div>
      {action}
    </div>
  );
}
