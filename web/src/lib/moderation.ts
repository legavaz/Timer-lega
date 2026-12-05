const RU_ROOTS = [
  "хуй",
  "хуя",
  "хуе",
  "хуё",
  "хую",
  "пизд",
  "бляд",
  "блят",
  "залуп",
  "мудак",
  "мудил",
  "долбоеб",
  "долбоёб",
  "пидор",
  "пидар",
  "педик",
  "гандон",
  "гондон",
  "шлюх",
  "сука",
  "сукин",
  "нахуй",
  "нихуя",
  "охуе",
  "отъеб",
  "уеб",
  "выеб",
  "съеб",
  "разъеб",
  "подъеб",
  "наеб",
  "заеб",
  "дроч",
  "манда",
  "вагин",
  "говно",
  "дерьм",
  "жоп",
  "срак",
  "обоср",
  "ебал",
  "ебан",
  "ебат",
  "ебуч",
  "ебли",
  "ебет",
  "ебёт",
];

const EN_WORDS = [
  "fuck",
  "shit",
  "bitch",
  "cunt",
  "asshole",
  "dick",
  "pussy",
  "whore",
  "slut",
  "nigger",
  "faggot",
];

const LINK_PATTERN = /(https?:\/\/|www\.|t\.me\/|@[a-z0-9_]{3,})/i;

export function normalizeForFilter(value: string): string {
  return value
    .normalize("NFKC")
    .toLowerCase()
    .replaceAll("ё", "е")
    .replace(/[^\p{L}\p{N}\s@:/._-]/gu, " ")
    .replace(/(.)\1{2,}/gu, "$1$1")
    .replace(/\s+/g, " ")
    .trim();
}

export function containsBlockedContent(value: string): boolean {
  const normalized = normalizeForFilter(value);
  if (!normalized) return false;
  if (LINK_PATTERN.test(value)) return true;

  const words = normalized.split(/[^a-zа-я0-9]+/).filter(Boolean);
  for (const word of words) {
    if (EN_WORDS.some((bad) => word.includes(bad))) return true;
    if (RU_ROOTS.some((root) => word.startsWith(root))) return true;
  }
  return false;
}

export function slugifyTag(value: string): string {
  return normalizeForFilter(value)
    .replace(/[^a-zа-я0-9]+/g, "-")
    .replace(/^-+|-+$/g, "")
    .slice(0, 60);
}
