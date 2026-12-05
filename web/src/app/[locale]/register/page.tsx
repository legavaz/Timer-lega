import { redirect } from "next/navigation";
import { getDictionary } from "@/i18n/dictionaries";
import type { Locale } from "@/i18n/config";
import { getCurrentUser } from "@/lib/session";
import { AuthShell } from "@/components/auth-shell";
import { RegisterForm } from "@/components/auth-forms";

export default async function RegisterPage({
  params,
}: {
  params: Promise<{ locale: string }>;
}) {
  const { locale: rawLocale } = await params;
  const locale = rawLocale as Locale;
  const dict = getDictionary(locale);
  const user = await getCurrentUser();
  if (user) redirect(`/${locale}`);

  return (
    <AuthShell
      eyebrow={dict.nav.register}
      title={dict.auth.registerTitle}
      subtitle={dict.auth.registerSubtitle}
    >
      <RegisterForm locale={locale} />
    </AuthShell>
  );
}
