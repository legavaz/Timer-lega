"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { useI18n } from "@/i18n/provider";

export function LocaleSwitcher() {
  const { locale } = useI18n();
  const pathname = usePathname();

  const target = (next: "ru" | "en") => {
    const parts = pathname.split("/");
    if (parts.length > 1) parts[1] = next;
    return parts.join("/") || `/${next}`;
  };

  return (
    <div className="flex rounded-full border border-border bg-surface p-0.5 text-[11px] font-semibold uppercase tracking-wide">
      {(["ru", "en"] as const).map((value) => (
        <Link
          key={value}
          href={target(value)}
          className={`rounded-full px-2.5 py-1 transition ${
            locale === value ? "bg-surface-2 text-foreground" : "text-muted hover:text-foreground"
          }`}
        >
          {value}
        </Link>
      ))}
    </div>
  );
}
