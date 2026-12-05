"use client";

import { useActionState, useMemo, useState } from "react";
import Link from "next/link";
import { AlertTriangle, Loader2, Save } from "lucide-react";
import { useI18n } from "@/i18n/provider";
import { saveProgramAction, type ProgramFormState } from "@/actions/programs";
import { formatBytes } from "@/lib/format";

type ExerciseOption = {
  id: string;
  name: string;
  visibility: "PUBLIC" | "PRIVATE";
  mediaSize: number;
  mediaCount: number;
  firstMediaId: string | null;
};

const ROUND_LIMIT = 1024 * 1024;
const PACKAGE_LIMIT = 10 * 1024 * 1024;

function errorText(code: string | undefined, dict: ReturnType<typeof useI18n>["dict"]) {
  if (!code) return "";
  const map: Record<string, string> = {
    VERIFY_REQUIRED: dict.errors.verifyRequired,
    INVALID: dict.errors.invalid,
    PROFANITY: dict.errors.profanity,
    EMPTY: dict.program.empty,
    ROUND_LIMIT: dict.errors.roundLimit,
    PACKAGE_LIMIT: dict.errors.packageLimit,
    GENERIC: dict.errors.generic,
  };
  return map[code] ?? dict.errors.generic;
}

export function ProgramForm({
  locale,
  exercises,
}: {
  locale: "ru" | "en";
  exercises: ExerciseOption[];
}) {
  const { dict } = useI18n();
  const [state, action, pending] = useActionState<ProgramFormState, FormData>(
    saveProgramAction,
    {},
  );
  const [name, setName] = useState("");
  const [prepareSec, setPrepareSec] = useState(3);
  const [workSec, setWorkSec] = useState(20);
  const [restSec, setRestSec] = useState(10);
  const [rounds, setRounds] = useState(8);
  const [selected, setSelected] = useState<string[]>(Array(8).fill(""));

  const byId = useMemo(
    () => new Map(exercises.map((exercise) => [exercise.id, exercise])),
    [exercises],
  );

  function changeRounds(value: number) {
    const next = Math.max(1, Math.min(99, value));
    setRounds(next);
    setSelected((current) => {
      const copy = [...current];
      if (copy.length < next) {
        return [...copy, ...Array(next - copy.length).fill("")];
      }
      return copy.slice(0, next);
    });
  }

  const roundSizes = selected.map((id) => (id ? byId.get(id)?.mediaSize ?? 0 : 0));
  const roundOverLimit = roundSizes.some((size) => size > ROUND_LIMIT);
  const total = [...new Set(selected.filter(Boolean))].reduce(
    (sum, id) => sum + (byId.get(id)?.mediaSize ?? 0),
    0,
  );
  const totalOverLimit = total > PACKAGE_LIMIT;
  const canSubmit =
    name.trim().length >= 2 &&
    selected.every(Boolean) &&
    !roundOverLimit &&
    !totalOverLimit &&
    !pending;

  return (
    <form action={action} className="space-y-6">
      <input type="hidden" name="locale" value={locale} />
      <input type="hidden" name="roundsJson" value={JSON.stringify(selected.map((exerciseId) => ({ exerciseId })))} />

      <div className="grid gap-4 sm:grid-cols-2">
        <label className="card p-4 text-xs font-semibold uppercase tracking-wide text-muted sm:col-span-2">
          {dict.program.name}
          <input
            name="name"
            value={name}
            onChange={(event) => setName(event.target.value)}
            required
            maxLength={80}
            className="mt-2 h-12 w-full rounded-xl border border-border bg-background px-4 text-base normal-case tracking-normal text-foreground outline-none focus:border-accent/60"
          />
        </label>
        {([
          ["prepareSec", dict.program.prepare, prepareSec, setPrepareSec, 0, 30],
          ["workSec", dict.program.work, workSec, setWorkSec, 1, 3600],
          ["restSec", dict.program.rest, restSec, setRestSec, 0, 3600],
        ] as const).map(([field, label, value, setter, min, max]) => (
          <label key={field} className="card p-4 text-xs font-semibold uppercase tracking-wide text-muted">
            {label}
            <input
              name={field}
              type="number"
              value={value}
              min={min}
              max={max}
              onChange={(event) => setter(Number(event.target.value))}
              className="mt-2 h-11 w-full rounded-xl border border-border bg-background px-3 text-base normal-case tracking-normal text-foreground outline-none focus:border-accent/60"
            />
          </label>
        ))}
        <label className="card p-4 text-xs font-semibold uppercase tracking-wide text-muted">
          {dict.program.rounds}
          <input
            name="rounds"
            type="number"
            value={rounds}
            min={1}
            max={99}
            onChange={(event) => changeRounds(Number(event.target.value))}
            className="mt-2 h-11 w-full rounded-xl border border-border bg-background px-3 text-base normal-case tracking-normal text-foreground outline-none focus:border-accent/60"
          />
        </label>
      </div>

      <div className="card overflow-hidden">
        <div className="flex flex-wrap items-center justify-between gap-3 border-b border-border px-4 py-3">
          <div>
            <p className="text-xs font-semibold uppercase tracking-wide text-muted">
              {dict.program.budgetTotal}
            </p>
            <p className="mt-0.5 text-xs text-muted">{dict.program.budgetLimit}</p>
          </div>
          <span
            className={`rounded-full border px-3 py-1 text-xs font-semibold ${
              totalOverLimit
                ? "border-accent/40 bg-accent-soft text-accent"
                : "border-border bg-surface-2 text-muted"
            }`}
          >
            {formatBytes(total)} / 10 MB
          </span>
        </div>

        <div className="divide-y divide-border">
          {selected.map((exerciseId, index) => {
            const exercise = exerciseId ? byId.get(exerciseId) : null;
            const size = exercise?.mediaSize ?? 0;
            const over = size > ROUND_LIMIT;
            return (
              <div
                key={index}
                className="grid gap-3 px-4 py-3 sm:grid-cols-[64px_1fr_auto] sm:items-center"
              >
                <span className="display text-sm font-semibold text-muted">
                  {String(index + 1).padStart(2, "0")}
                </span>
                <select
                  value={exerciseId}
                  onChange={(event) => {
                    const copy = [...selected];
                    copy[index] = event.target.value;
                    setSelected(copy);
                  }}
                  className="h-11 w-full rounded-xl border border-border bg-background px-3 text-sm outline-none focus:border-accent/60"
                >
                  <option value="">{dict.program.chooseExercise}</option>
                  {exercises.map((option) => (
                    <option key={option.id} value={option.id}>
                      {option.name} · {formatBytes(option.mediaSize)}
                      {option.visibility === "PRIVATE" ? ` · ${dict.common.private}` : ""}
                    </option>
                  ))}
                </select>
                <span className={`text-xs ${over ? "text-accent" : "text-muted"}`}>
                  {exercise ? `${formatBytes(size)} / 1 MB` : "—"}
                </span>
              </div>
            );
          })}
        </div>
      </div>

      {roundOverLimit ? (
        <div className="flex items-center gap-2 rounded-xl border border-accent/30 bg-accent-soft px-3 py-2 text-xs text-accent">
          <AlertTriangle className="size-4" />
          {dict.errors.roundLimit}
        </div>
      ) : null}
      {totalOverLimit ? (
        <div className="flex items-center gap-2 rounded-xl border border-accent/30 bg-accent-soft px-3 py-2 text-xs text-accent">
          <AlertTriangle className="size-4" />
          {dict.errors.packageLimit}
        </div>
      ) : null}
      {state.error ? (
        <p className="rounded-xl border border-accent/30 bg-accent-soft px-3 py-2 text-xs text-accent">
          {errorText(state.error, dict)}
        </p>
      ) : null}

      {!exercises.length ? (
        <p className="text-sm text-muted">
          {dict.program.empty}{" "}
          <Link href={`/${locale}/exercises/new`} className="text-accent hover:underline">
            {dict.nav.newExercise}
          </Link>
        </p>
      ) : null}

      <button
        type="submit"
        disabled={!canSubmit}
        className="flex w-full items-center justify-center gap-2 rounded-full bg-accent px-5 py-3 text-sm font-semibold text-black transition hover:brightness-110 disabled:opacity-50"
      >
        {pending ? <Loader2 className="size-4 animate-spin" /> : <Save className="size-4" />}
        {dict.program.save}
      </button>
    </form>
  );
}
