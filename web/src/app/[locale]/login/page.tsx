import { redirect } from "next/navigation";
import { getDictionary } from "@/i18n/dictionaries";
import type { Locale } from "@/i18n/config";
import { getCurrentUser } from "@/lib/session";
import { AuthShell } from "@/components/auth-shell";
import { LoginForm } from "@/components/auth-forms";

export default async function LoginPage({
  params,
  searchParams,
}: {
  params: Promise<{ locale: string }>;
  searchParams: Promise<{ next?: string; reset?: string }>;
}) {
  const { locale: rawLocale } = await params;
  const locale = rawLocale as Locale;
  const dict = getDictionary(locale);
  const user = await getCurrentUser();
  if (user) redirect(`/${locale}`);
  const query = await searchParams;

  return (
    <AuthShell
      eyebrow={dict.nav.login}
      title={dict.auth.loginTitle}
      subtitle={dict.auth.loginSubtitle}
    >
      <LoginForm locale={locale} next={query.next} reset={query.reset === "1"} />
    </AuthShell>
  );
}
