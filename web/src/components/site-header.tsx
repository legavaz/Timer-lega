"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { useState } from "react";
import { LogIn, LogOut, Menu, Plus, Shield, UserRound, X } from "lucide-react";
import { useI18n } from "@/i18n/provider";
import { logoutAction } from "@/actions/auth";
import { LocaleSwitcher } from "@/components/locale-switcher";

type HeaderUser = {
  name: string;
  email: string;
  role: "USER" | "ADMIN";
  emailVerified: boolean;
} | null;

export function SiteHeader({ user }: { user: HeaderUser }) {
  const { locale, dict } = useI18n();
  const pathname = usePathname();
  const [open, setOpen] = useState(false);

  const links = [
    { href: `/${locale}`, label: dict.nav.home },
    { href: `/${locale}/my`, label: dict.nav.my },
    { href: `/${locale}/exercises/new`, label: dict.nav.newExercise },
    { href: `/${locale}/programs/new`, label: dict.nav.newProgram },
  ];

  return (
    <header className="sticky top-0 z-40 border-b border-border/80 bg-background/85 backdrop-blur-xl">
      <div className="mx-auto flex h-16 max-w-6xl items-center gap-4 px-4 sm:px-6">
        <Link href={`/${locale}`} className="group flex items-center gap-2.5">
          <span className="grid size-9 place-items-center rounded-full bg-accent text-sm font-bold text-black">
            TL
          </span>
          <span className="display text-sm font-semibold tracking-tight sm:text-base">
            {dict.brand}
          </span>
        </Link>

        <nav className="ml-4 hidden items-center gap-1 md:flex">
          {links.map((link) => {
            const active = pathname === link.href;
            return (
              <Link
                key={link.href}
                href={link.href}
                className={`rounded-full px-3 py-2 text-sm transition ${
                  active
                    ? "bg-surface-2 text-foreground"
                    : "text-muted hover:bg-surface hover:text-foreground"
                }`}
              >
                {link.label}
              </Link>
            );
          })}
          {user?.role === "ADMIN" ? (
            <Link
              href={`/${locale}/admin`}
              className="flex items-center gap-1.5 rounded-full px-3 py-2 text-sm text-muted transition hover:bg-surface hover:text-foreground"
            >
              <Shield className="size-4" />
              {dict.nav.admin}
            </Link>
          ) : null}
        </nav>

        <div className="ml-auto flex items-center gap-2">
          <LocaleSwitcher />
          {user ? (
            <div className="hidden items-center gap-2 sm:flex">
              <div className="flex items-center gap-2 rounded-full border border-border bg-surface px-3 py-1.5 text-xs">
                <UserRound className="size-3.5 text-muted" />
                <span className="max-w-28 truncate">{user.name}</span>
                {!user.emailVerified ? (
                  <span className="size-1.5 rounded-full bg-accent" title={dict.auth.verifyBanner} />
                ) : null}
              </div>
              <form action={logoutAction}>
                <button
                  type="submit"
                  className="grid size-9 place-items-center rounded-full border border-border text-muted transition hover:text-foreground"
                  title={dict.nav.logout}
                >
                  <LogOut className="size-4" />
                </button>
              </form>
            </div>
          ) : (
            <div className="hidden items-center gap-2 sm:flex">
              <Link
                href={`/${locale}/login`}
                className="rounded-full px-3 py-2 text-sm text-muted transition hover:text-foreground"
              >
                {dict.nav.login}
              </Link>
              <Link
                href={`/${locale}/register`}
                className="flex items-center gap-1.5 rounded-full bg-accent px-4 py-2 text-sm font-semibold text-black transition hover:brightness-110"
              >
                <Plus className="size-4" />
                {dict.nav.register}
              </Link>
            </div>
          )}
          <button
            type="button"
            onClick={() => setOpen((value) => !value)}
            className="grid size-9 place-items-center rounded-full border border-border text-muted md:hidden"
            aria-label="Menu"
          >
            {open ? <X className="size-4" /> : <Menu className="size-4" />}
          </button>
        </div>
      </div>

      {open ? (
        <div className="border-t border-border bg-background px-4 py-4 md:hidden">
          <div className="flex flex-col gap-1">
            {links.map((link) => (
              <Link
                key={link.href}
                href={link.href}
                onClick={() => setOpen(false)}
                className="rounded-xl px-3 py-2.5 text-sm text-muted hover:bg-surface hover:text-foreground"
              >
                {link.label}
              </Link>
            ))}
            {user ? (
              <form action={logoutAction} className="mt-2">
                <button
                  type="submit"
                  className="flex w-full items-center gap-2 rounded-xl bg-surface-2 px-3 py-2.5 text-sm"
                >
                  <LogOut className="size-4" />
                  {dict.nav.logout}
                </button>
              </form>
            ) : (
              <div className="mt-2 grid grid-cols-2 gap-2">
                <Link
                  href={`/${locale}/login`}
                  onClick={() => setOpen(false)}
                  className="flex items-center justify-center gap-2 rounded-xl border border-border px-3 py-2.5 text-sm"
                >
                  <LogIn className="size-4" />
                  {dict.nav.login}
                </Link>
                <Link
                  href={`/${locale}/register`}
                  onClick={() => setOpen(false)}
                  className="rounded-xl bg-accent px-3 py-2.5 text-center text-sm font-semibold text-black"
                >
                  {dict.nav.register}
                </Link>
              </div>
            )}
          </div>
        </div>
      ) : null}
    </header>
  );
}
