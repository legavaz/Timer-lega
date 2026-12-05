import { PrismaClient } from "@prisma/client";
import bcrypt from "bcryptjs";
import { SYSTEM_TAGS } from "../src/lib/tags";

const prisma = new PrismaClient();

async function main() {
  for (const tag of SYSTEM_TAGS) {
    await prisma.tag.upsert({
      where: { slug: tag.slug },
      update: {
        kind: tag.kind,
        nameRu: tag.nameRu,
        nameEn: tag.nameEn,
      },
      create: tag,
    });
  }

  const email = process.env.ADMIN_EMAIL?.trim().toLowerCase();
  const password = process.env.ADMIN_PASSWORD;
  if (email && password && password.length >= 8) {
    await prisma.user.upsert({
      where: { email },
      update: { role: "ADMIN", emailVerified: new Date() },
      create: {
        email,
        name: process.env.ADMIN_NAME || "Admin",
        passwordHash: await bcrypt.hash(password, 12),
        role: "ADMIN",
        emailVerified: new Date(),
      },
    });
    console.log(`Admin ready: ${email}`);
  } else {
    console.log("ADMIN_EMAIL / ADMIN_PASSWORD not set — admin user skipped.");
  }

  console.log(`Seeded ${SYSTEM_TAGS.length} system tags.`);
}

main()
  .catch((error) => {
    console.error(error);
    process.exit(1);
  })
  .finally(async () => {
    await prisma.$disconnect();
  });
