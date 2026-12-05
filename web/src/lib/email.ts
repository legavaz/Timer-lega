type Mail = {
  to: string;
  subject: string;
  text: string;
  html: string;
};

export async function sendMail(mail: Mail) {
  const apiKey = process.env.RESEND_API_KEY;
  if (!apiKey) {
    console.log("\n=== EMAIL (dev) ===");
    console.log(`To: ${mail.to}`);
    console.log(`Subject: ${mail.subject}`);
    console.log(mail.text);
    console.log("===================\n");
    return;
  }

  const response = await fetch("https://api.resend.com/emails", {
    method: "POST",
    headers: {
      Authorization: `Bearer ${apiKey}`,
      "Content-Type": "application/json",
    },
    body: JSON.stringify({
      from: process.env.EMAIL_FROM || "Timer lega <noreply@example.com>",
      to: mail.to,
      subject: mail.subject,
      text: mail.text,
      html: mail.html,
    }),
  });

  if (!response.ok) {
    const body = await response.text();
    throw new Error(`Email failed: ${response.status} ${body}`);
  }
}

export function appUrl() {
  return (
    process.env.NEXT_PUBLIC_APP_URL ||
    process.env.AUTH_URL ||
    "http://localhost:3000"
  ).replace(/\/$/, "");
}

export async function sendVerificationEmail(
  email: string,
  name: string,
  token: string,
  locale: "ru" | "en",
) {
  const url = `${appUrl()}/${locale}/verify?token=${token}`;
  await sendMail({
    to: email,
    subject: locale === "ru" ? "Подтвердите email — Таймер lega" : "Verify your email — Timer lega",
    text:
      locale === "ru"
        ? `Привет, ${name}!\n\nПодтвердите email: ${url}\n\nСсылка действует 24 часа.`
        : `Hi ${name}!\n\nVerify your email: ${url}\n\nThe link is valid for 24 hours.`,
    html: `<p>${locale === "ru" ? "Привет" : "Hi"}, ${name}!</p><p><a href="${url}">${locale === "ru" ? "Подтвердить email" : "Verify email"}</a></p>`,
  });
}

export async function sendResetEmail(
  email: string,
  name: string,
  token: string,
  locale: "ru" | "en",
) {
  const url = `${appUrl()}/${locale}/reset?token=${token}`;
  await sendMail({
    to: email,
    subject: locale === "ru" ? "Сброс пароля — Таймер lega" : "Password reset — Timer lega",
    text:
      locale === "ru"
        ? `Привет, ${name}!\n\nСброс пароля: ${url}\n\nСсылка действует 1 час.`
        : `Hi ${name}!\n\nReset your password: ${url}\n\nThe link is valid for 1 hour.`,
    html: `<p>${locale === "ru" ? "Привет" : "Hi"}, ${name}!</p><p><a href="${url}">${locale === "ru" ? "Сбросить пароль" : "Reset password"}</a></p>`,
  });
}
