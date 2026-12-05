"use client";

import Link from "next/link";
import { ArrowUpRight } from "lucide-react";
import { useI18n } from "@/i18n/provider";

export function SiteFooter() {
  const { locale, dict } = useI18n();
  return (
    <footer className="mt-20 border-t border-border/70">
      <div className="mx-auto flex max-w-6xl flex-col gap-4 px-4 py-8 text-sm text-muted sm:flex-row sm:items-center sm:justify-between sm:px-6">
        <div>
          <p className="display text-sm font-semibold text-foreground">{dict.brand}</p>
          <p className="mt-1">{dict.footer.tagline}</p>
        </div>
        <div className="flex items-center gap-5">
          <Link href={`/${locale}/my`} className="transition hover:text-foreground">
            {dict.nav.my}
          </Link>
          <a
            href="https://github.com/legavaz/Timer-lega/releases"
            target="_blank"
            rel="noreferrer"
            className="inline-flex items-center gap-1 transition hover:text-foreground"
          >
            {dict.footer.releases}
            <ArrowUpRight className="size-3.5" />
          </a>
        </div>
      </div>
    </footer>
  );
}
