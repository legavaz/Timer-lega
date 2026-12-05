import { randomBytes } from "node:crypto";
import { prisma } from "@/lib/prisma";
import type { TokenType } from "@prisma/client";

const TTL: Record<TokenType, number> = {
  EMAIL_VERIFY: 24 * 60 * 60 * 1000,
  PASSWORD_RESET: 60 * 60 * 1000,
};

export async function createToken(userId: string, type: TokenType) {
  await prisma.emailToken.deleteMany({
    where: { userId, type, usedAt: null },
  });
  const token = randomBytes(32).toString("hex");
  await prisma.emailToken.create({
    data: {
      token,
      type,
      userId,
      expiresAt: new Date(Date.now() + TTL[type]),
    },
  });
  return token;
}

export async function consumeToken(token: string, type: TokenType) {
  const record = await prisma.emailToken.findUnique({ where: { token } });
  if (
    !record ||
    record.type !== type ||
    record.usedAt ||
    record.expiresAt.getTime() < Date.now()
  ) {
    return null;
  }
  await prisma.emailToken.update({
    where: { id: record.id },
    data: { usedAt: new Date() },
  });
  return record.userId;
}
