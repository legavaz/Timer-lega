import Link from "next/link";
import { getDictionary } from "@/i18n/dictionaries";
import type { Locale } from "@/i18n/config";
import { AuthShell } from "@/components/auth-shell";
import { ResendVerificationForm } from "@/components/auth-forms";

export default async function VerifySentPage({
  params,
}: {
  params: Promise<{ locale: string }>;
}) {
  const { locale: rawLocale } = await params;
  const locale = rawLocale as Locale;
  const dict = getDictionary(locale);

  return (
    <AuthShell
      eyebrow={dict.auth.verifyTitle}
      title={dict.auth.verifyTitle}
      subtitle={dict.auth.verifySent}
    >
      <Link
        href={`/${locale}`}
        className="grid h-12 place-items-center rounded-full border border-border text-sm text-muted transition hover:text-foreground"
      >
        {dict.nav.home}
      </Link>
      <ResendVerificationForm locale={locale} />
    </AuthShell>
  );
}
