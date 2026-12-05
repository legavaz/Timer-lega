"use server";

import bcrypt from "bcryptjs";
import { redirect } from "next/navigation";
import { z } from "zod";
import { prisma } from "@/lib/prisma";
import { createToken, consumeToken } from "@/lib/tokens";
import { sendResetEmail, sendVerificationEmail } from "@/lib/email";
import { containsBlockedContent } from "@/lib/moderation";

export type AccountState = { error?: string; ok?: boolean };

const emailSchema = z.string().email().max(160);
const passwordSchema = z.string().min(8).max(128);
const nameSchema = z.string().trim().min(2).max(60);

function localeOf(formData: FormData) {
  const value = String(formData.get("locale") || "ru");
  return value === "en" ? "en" : "ru";
}

export async function registerAction(
  _prev: AccountState,
  formData: FormData,
): Promise<AccountState> {
  const locale = localeOf(formData);
  const email = String(formData.get("email") || "").trim().toLowerCase();
  const name = String(formData.get("name") || "").trim();
  const password = String(formData.get("password") || "");

  if (!emailSchema.safeParse(email).success) return { error: "INVALID" };
  if (!nameSchema.safeParse(name).success || containsBlockedContent(name)) {
    return { error: containsBlockedContent(name) ? "PROFANITY" : "INVALID" };
  }
  if (!passwordSchema.safeParse(password).success) return { error: "PASSWORD_SHORT" };

  const existing = await prisma.user.findUnique({ where: { email } });
  if (existing) return { error: "EMAIL_TAKEN" };

  const user = await prisma.user.create({
    data: {
      email,
      name,
      passwordHash: await bcrypt.hash(password, 12),
    },
  });

  const token = await createToken(user.id, "EMAIL_VERIFY");
  try {
    await sendVerificationEmail(user.email, user.name, token, locale);
  } catch (error) {
    console.error("verification email failed", error);
  }

  redirect(`/${locale}/verify/sent`);
}

export async function resendVerificationAction(
  _prev: AccountState,
  formData: FormData,
): Promise<AccountState> {
  const locale = localeOf(formData);
  const email = String(formData.get("email") || "").trim().toLowerCase();
  if (!emailSchema.safeParse(email).success) return { ok: true };
  const user = await prisma.user.findUnique({ where: { email } });
  if (user && !user.emailVerified) {
    const token = await createToken(user.id, "EMAIL_VERIFY");
    try {
      await sendVerificationEmail(user.email, user.name, token, locale);
    } catch (error) {
      console.error("verification email failed", error);
    }
  }
  return { ok: true };
}

export async function forgotAction(
  _prev: AccountState,
  formData: FormData,
): Promise<AccountState> {
  const locale = localeOf(formData);
  const email = String(formData.get("email") || "").trim().toLowerCase();
  if (!emailSchema.safeParse(email).success) return { ok: true };

  const user = await prisma.user.findUnique({ where: { email } });
  if (user) {
    const token = await createToken(user.id, "PASSWORD_RESET");
    try {
      await sendResetEmail(user.email, user.name, token, locale);
    } catch (error) {
      console.error("reset email failed", error);
    }
  }
  return { ok: true };
}

export async function resetAction(
  _prev: AccountState,
  formData: FormData,
): Promise<AccountState> {
  const locale = localeOf(formData);
  const token = String(formData.get("token") || "");
  const password = String(formData.get("password") || "");
  if (!token || !passwordSchema.safeParse(password).success) {
    return { error: "PASSWORD_SHORT" };
  }
  const userId = await consumeToken(token, "PASSWORD_RESET");
  if (!userId) return { error: "INVALID" };
  await prisma.user.update({
    where: { id: userId },
    data: { passwordHash: await bcrypt.hash(password, 12) },
  });
  redirect(`/${locale}/login?reset=1`);
}
