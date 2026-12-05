import type { TagKind } from "@prisma/client";

export type SystemTag = {
  slug: string;
  kind: TagKind;
  nameRu: string;
  nameEn: string;
};

export const SYSTEM_TAGS: SystemTag[] = [
  { slug: "purpose:warmup", kind: "PURPOSE", nameRu: "Разминка", nameEn: "Warm-up" },
  { slug: "purpose:strength", kind: "PURPOSE", nameRu: "Сила", nameEn: "Strength" },
  { slug: "purpose:cardio", kind: "PURPOSE", nameRu: "Кардио", nameEn: "Cardio" },
  { slug: "purpose:mobility", kind: "PURPOSE", nameRu: "Мобильность", nameEn: "Mobility" },
  { slug: "purpose:coordination", kind: "PURPOSE", nameRu: "Координация", nameEn: "Coordination" },
  { slug: "purpose:recovery", kind: "PURPOSE", nameRu: "Восстановление", nameEn: "Recovery" },

  { slug: "muscle:legs", kind: "MUSCLE", nameRu: "Ноги", nameEn: "Legs" },
  { slug: "muscle:glutes", kind: "MUSCLE", nameRu: "Ягодицы", nameEn: "Glutes" },
  { slug: "muscle:back", kind: "MUSCLE", nameRu: "Спина", nameEn: "Back" },
  { slug: "muscle:chest", kind: "MUSCLE", nameRu: "Грудь", nameEn: "Chest" },
  { slug: "muscle:shoulders", kind: "MUSCLE", nameRu: "Плечи", nameEn: "Shoulders" },
  { slug: "muscle:arms", kind: "MUSCLE", nameRu: "Руки", nameEn: "Arms" },
  { slug: "muscle:core", kind: "MUSCLE", nameRu: "Кор", nameEn: "Core" },
  { slug: "muscle:fullbody", kind: "MUSCLE", nameRu: "Всё тело", nameEn: "Full body" },

  { slug: "equipment:none", kind: "EQUIPMENT", nameRu: "Без оборудования", nameEn: "No equipment" },
  { slug: "equipment:dumbbells", kind: "EQUIPMENT", nameRu: "Гантели", nameEn: "Dumbbells" },
  { slug: "equipment:kettlebells", kind: "EQUIPMENT", nameRu: "Гири", nameEn: "Kettlebells" },
  { slug: "equipment:bands", kind: "EQUIPMENT", nameRu: "Резинки", nameEn: "Bands" },
  { slug: "equipment:machines", kind: "EQUIPMENT", nameRu: "Тренажёры", nameEn: "Machines" },

  { slug: "difficulty:easy", kind: "DIFFICULTY", nameRu: "Лёгкое", nameEn: "Easy" },
  { slug: "difficulty:medium", kind: "DIFFICULTY", nameRu: "Среднее", nameEn: "Medium" },
  { slug: "difficulty:hard", kind: "DIFFICULTY", nameRu: "Сложное", nameEn: "Hard" },
];

export const TAG_KIND_ORDER: TagKind[] = [
  "PURPOSE",
  "MUSCLE",
  "EQUIPMENT",
  "DIFFICULTY",
  "FREE",
];

export function tagLabel(
  tag: { nameRu: string; nameEn: string },
  locale: "ru" | "en",
) {
  return locale === "en" ? tag.nameEn : tag.nameRu;
}
