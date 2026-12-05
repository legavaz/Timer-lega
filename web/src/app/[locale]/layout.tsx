import { notFound } from "next/navigation";
import { isLocale, locales, type Locale } from "@/i18n/config";
import { getDictionary } from "@/i18n/dictionaries";
import { I18nProvider } from "@/i18n/provider";
import { SiteHeader } from "@/components/site-header";
import { SiteFooter } from "@/components/site-footer";
import { LocaleHtml } from "@/components/locale-html";
import { getCurrentUser } from "@/lib/session";

export function generateStaticParams() {
  return locales.map((locale) => ({ locale }));
}

export default async function LocaleLayout({
  children,
  params,
}: {
  children: React.ReactNode;
  params: Promise<{ locale: string }>;
}) {
  const { locale } = await params;
  if (!isLocale(locale)) notFound();

  const typedLocale = locale as Locale;
  const dict = getDictionary(typedLocale);
  const user = await getCurrentUser();

  return (
    <I18nProvider locale={typedLocale} dict={dict}>
      <LocaleHtml locale={typedLocale} />
      <div className="flex min-h-screen flex-col">
        <SiteHeader
          user={
            user
              ? {
                  name: user.name,
                  email: user.email,
                  role: user.role,
                  emailVerified: Boolean(user.emailVerified),
                }
              : null
          }
        />
        <main className="flex-1">{children}</main>
        <SiteFooter />
      </div>
    </I18nProvider>
  );
}
