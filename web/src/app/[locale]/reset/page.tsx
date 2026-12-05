import Link from "next/link";
import { getDictionary } from "@/i18n/dictionaries";
import type { Locale } from "@/i18n/config";
import { AuthShell } from "@/components/auth-shell";
import { ResetForm } from "@/components/auth-forms";

export default async function ResetPage({
  params,
  searchParams,
}: {
  params: Promise<{ locale: string }>;
  searchParams: Promise<{ token?: string }>;
}) {
  const { locale: rawLocale } = await params;
  const locale = rawLocale as Locale;
  const dict = getDictionary(locale);
  const { token } = await searchParams;

  return (
    <AuthShell
      eyebrow={dict.auth.resetTitle}
      title={dict.auth.resetTitle}
      subtitle={locale === "en" ? "Choose a new password." : "Придумайте новый пароль."}
    >
      {token ? (
        <ResetForm locale={locale} token={token} />
      ) : (
        <div className="space-y-3 text-sm text-muted">
          <p>{dict.auth.verifyInvalid}</p>
          <Link href={`/${locale}/forgot`} className="text-accent hover:underline">
            {dict.auth.resetRequest}
          </Link>
        </div>
      )}
    </AuthShell>
  );
}
