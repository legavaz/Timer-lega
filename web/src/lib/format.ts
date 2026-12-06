export function formatBytes(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(0)} KB`;
  if (bytes < 1024 * 1024 * 1024) return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
  return `${(bytes / (1024 * 1024 * 1024)).toFixed(1)} GB`;
}

export function formatSeconds(seconds: number): string {
  const m = Math.floor(seconds / 60);
  const s = seconds % 60;
  return `${String(m).padStart(2, "0")}:${String(s).padStart(2, "0")}`;
}

export function exercisesCount(locale: string, count: number): string {
  if (locale === "en") return count === 1 ? "exercise" : "exercises";
  const mod10 = count % 10;
  const mod100 = count % 100;
  if (mod10 === 1 && mod100 !== 11) return "упражнение";
  if (mod10 >= 2 && mod10 <= 4 && !(mod100 >= 12 && mod100 <= 14)) return "упражнения";
  return "упражнений";
}

export function totalDuration(prepare: number, work: number, rest: number, rounds: number) {
  return prepare + work * rounds + rest * Math.max(0, rounds - 1);
}

export function starsLabel(value: number) {
  return value > 0 ? value.toFixed(1) : "—";
}
