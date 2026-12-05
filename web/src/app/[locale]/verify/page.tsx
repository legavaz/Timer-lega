import Link from "next/link";
import { getDictionary } from "@/i18n/dictionaries";
import type { Locale } from "@/i18n/config";
import { consumeToken } from "@/lib/tokens";
import { prisma } from "@/lib/prisma";
import { AuthShell } from "@/components/auth-shell";

export default async function VerifyPage({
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

  const userId = token ? await consumeToken(token, "EMAIL_VERIFY") : null;
  if (userId) {
    await prisma.user.update({
      where: { id: userId },
      data: { emailVerified: new Date() },
    });
  }

  return (
    <AuthShell
      eyebrow={dict.auth.verifyTitle}
      title={dict.auth.verifyTitle}
      subtitle={userId ? dict.auth.verifySuccess : dict.auth.verifyInvalid}
    >
      <div className="flex flex-col gap-3">
        <Link
          href={`/${locale}/login`}
          className="grid h-12 place-items-center rounded-full bg-accent text-sm font-semibold text-black"
        >
          {dict.auth.login}
        </Link>
        <Link
          href={`/${locale}`}
          className="text-center text-xs text-muted hover:text-foreground"
        >
          {dict.nav.home}
        </Link>
      </div>
    </AuthShell>
  );
}
