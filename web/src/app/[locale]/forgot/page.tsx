import { getDictionary } from "@/i18n/dictionaries";
import type { Locale } from "@/i18n/config";
import { AuthShell } from "@/components/auth-shell";
import { ForgotForm } from "@/components/auth-forms";

export default async function ForgotPage({
  params,
}: {
  params: Promise<{ locale: string }>;
}) {
  const { locale: rawLocale } = await params;
  const locale = rawLocale as Locale;
  const dict = getDictionary(locale);

  return (
    <AuthShell
      eyebrow={dict.auth.resetRequest}
      title={dict.auth.resetRequest}
      subtitle={locale === "en" ? "Enter your email and we will send a reset link." : "Укажите email — мы отправим ссылку для сброса пароля."}
    >
      <ForgotForm locale={locale} />
    </AuthShell>
  );
}
