"use client";

import { useActionState, useState } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { signIn } from "next-auth/react";
import { Loader2, LogIn, UserPlus } from "lucide-react";
import { useI18n } from "@/i18n/provider";
import {
  registerAction,
  forgotAction,
  resetAction,
  resendVerificationAction,
  type AccountState,
} from "@/actions/account";

function message(code: string | undefined, dict: ReturnType<typeof useI18n>["dict"]) {
  if (!code) return "";
  const map: Record<string, string> = {
    INVALID: dict.errors.invalid,
    PROFANITY: dict.errors.profanity,
    PASSWORD_SHORT: dict.errors.passwordShort,
    EMAIL_TAKEN: dict.errors.emailTaken,
    GENERIC: dict.errors.generic,
  };
  return map[code] ?? dict.errors.generic;
}

export function LoginForm({
  locale,
  next,
  reset,
}: {
  locale: "ru" | "en";
  next?: string;
  reset?: boolean;
}) {
  const { dict } = useI18n();
  const router = useRouter();
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState("");
  const [pending, setPending] = useState(false);

  async function submit(event: React.FormEvent) {
    event.preventDefault();
    setPending(true);
    setError("");
    const result = await signIn("credentials", {
      email,
      password,
      redirect: false,
    });
    setPending(false);
    if (result?.error) {
      setError(dict.errors.badCredentials);
      return;
    }
    router.push(next || `/${locale}`);
    router.refresh();
  }

  return (
    <form onSubmit={submit} className="space-y-4">
      {reset ? (
        <p className="rounded-xl border border-success/30 bg-success/10 px-3 py-2 text-xs text-success">
          {locale === "en" ? "Password updated." : "Пароль обновлён."}
        </p>
      ) : null}
      <label className="block text-xs font-semibold uppercase tracking-wide text-muted">
        {dict.auth.email}
        <input
          type="email"
          value={email}
          onChange={(event) => setEmail(event.target.value)}
          required
          className="mt-2 h-12 w-full rounded-xl border border-border bg-background px-4 text-sm normal-case tracking-normal outline-none focus:border-accent/60"
        />
      </label>
      <label className="block text-xs font-semibold uppercase tracking-wide text-muted">
        {dict.auth.password}
        <input
          type="password"
          value={password}
          onChange={(event) => setPassword(event.target.value)}
          required
          minLength={8}
          className="mt-2 h-12 w-full rounded-xl border border-border bg-background px-4 text-sm normal-case tracking-normal outline-none focus:border-accent/60"
        />
      </label>
      {error ? <p className="text-xs text-accent">{error}</p> : null}
      <button
        type="submit"
        disabled={pending}
        className="flex h-12 w-full items-center justify-center gap-2 rounded-full bg-accent text-sm font-semibold text-black disabled:opacity-60"
      >
        {pending ? <Loader2 className="size-4 animate-spin" /> : <LogIn className="size-4" />}
        {dict.auth.login}
      </button>
      <div className="flex items-center justify-between text-xs text-muted">
        <Link href={`/${locale}/forgot`} className="hover:text-foreground">
          {dict.auth.forgot}
        </Link>
        <span>
          {dict.auth.noAccount}{" "}
          <Link href={`/${locale}/register`} className="text-accent hover:underline">
            {dict.auth.register}
          </Link>
        </span>
      </div>
    </form>
  );
}

export function RegisterForm({ locale }: { locale: "ru" | "en" }) {
  const { dict } = useI18n();
  const [state, action, pending] = useActionState<AccountState, FormData>(
    registerAction,
    {},
  );

  return (
    <form action={action} className="space-y-4">
      <input type="hidden" name="locale" value={locale} />
      <label className="block text-xs font-semibold uppercase tracking-wide text-muted">
        {dict.auth.name}
        <input
          name="name"
          required
          minLength={2}
          maxLength={60}
          className="mt-2 h-12 w-full rounded-xl border border-border bg-background px-4 text-sm normal-case tracking-normal outline-none focus:border-accent/60"
        />
      </label>
      <label className="block text-xs font-semibold uppercase tracking-wide text-muted">
        {dict.auth.email}
        <input
          name="email"
          type="email"
          required
          className="mt-2 h-12 w-full rounded-xl border border-border bg-background px-4 text-sm normal-case tracking-normal outline-none focus:border-accent/60"
        />
      </label>
      <label className="block text-xs font-semibold uppercase tracking-wide text-muted">
        {dict.auth.password}
        <input
          name="password"
          type="password"
          required
          minLength={8}
          className="mt-2 h-12 w-full rounded-xl border border-border bg-background px-4 text-sm normal-case tracking-normal outline-none focus:border-accent/60"
        />
      </label>
      <p className="text-[11px] text-muted">{dict.auth.passwordHint}</p>
      {state.error ? <p className="text-xs text-accent">{message(state.error, dict)}</p> : null}
      <button
        type="submit"
        disabled={pending}
        className="flex h-12 w-full items-center justify-center gap-2 rounded-full bg-accent text-sm font-semibold text-black disabled:opacity-60"
      >
        {pending ? <Loader2 className="size-4 animate-spin" /> : <UserPlus className="size-4" />}
        {dict.auth.register}
      </button>
      <p className="text-center text-xs text-muted">
        {dict.auth.hasAccount}{" "}
        <Link href={`/${locale}/login`} className="text-accent hover:underline">
          {dict.auth.login}
        </Link>
      </p>
    </form>
  );
}

export function ForgotForm({ locale }: { locale: "ru" | "en" }) {
  const { dict } = useI18n();
  const [state, action, pending] = useActionState<AccountState, FormData>(forgotAction, {});
  return (
    <form action={action} className="space-y-4">
      <input type="hidden" name="locale" value={locale} />
      <label className="block text-xs font-semibold uppercase tracking-wide text-muted">
        {dict.auth.email}
        <input
          name="email"
          type="email"
          required
          className="mt-2 h-12 w-full rounded-xl border border-border bg-background px-4 text-sm normal-case tracking-normal outline-none focus:border-accent/60"
        />
      </label>
      {state.ok ? <p className="text-xs text-success">{dict.auth.resetSent}</p> : null}
      <button
        type="submit"
        disabled={pending}
        className="h-12 w-full rounded-full bg-accent text-sm font-semibold text-black disabled:opacity-60"
      >
        {dict.auth.resetRequest}
      </button>
    </form>
  );
}

export function ResendVerificationForm({ locale }: { locale: "ru" | "en" }) {
  const { dict } = useI18n();
  const [state, action, pending] = useActionState<AccountState, FormData>(
    resendVerificationAction,
    {},
  );
  return (
    <form action={action} className="mt-5 space-y-2 border-t border-border pt-5">
      <input type="hidden" name="locale" value={locale} />
      <label className="block text-[11px] uppercase tracking-wide text-muted">
        {dict.auth.email}
        <input
          name="email"
          type="email"
          required
          className="mt-1.5 h-11 w-full rounded-xl border border-border bg-background px-3 text-sm normal-case tracking-normal text-foreground outline-none focus:border-accent/60"
        />
      </label>
      {state.ok ? <p className="text-xs text-success">{dict.auth.verifySent}</p> : null}
      <button
        type="submit"
        disabled={pending}
        className="h-11 w-full rounded-full border border-border text-sm text-muted disabled:opacity-60"
      >
        {dict.auth.resend}
      </button>
    </form>
  );
}

export function ResetForm({ locale, token }: { locale: "ru" | "en"; token: string }) {
  const { dict } = useI18n();
  const [state, action, pending] = useActionState<AccountState, FormData>(resetAction, {});
  return (
    <form action={action} className="space-y-4">
      <input type="hidden" name="locale" value={locale} />
      <input type="hidden" name="token" value={token} />
      <label className="block text-xs font-semibold uppercase tracking-wide text-muted">
        {dict.auth.newPassword}
        <input
          name="password"
          type="password"
          required
          minLength={8}
          className="mt-2 h-12 w-full rounded-xl border border-border bg-background px-4 text-sm normal-case tracking-normal outline-none focus:border-accent/60"
        />
      </label>
      {state.error ? <p className="text-xs text-accent">{message(state.error, dict)}</p> : null}
      <button
        type="submit"
        disabled={pending}
        className="h-12 w-full rounded-full bg-accent text-sm font-semibold text-black disabled:opacity-60"
      >
        {dict.auth.savePassword}
      </button>
    </form>
  );
}
