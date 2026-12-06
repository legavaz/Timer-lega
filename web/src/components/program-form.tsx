"use client";

import { useActionState, useMemo, useState } from "react";
import Link from "next/link";
import { AlertTriangle, Copy, Loader2, Plus, Save, Trash2 } from "lucide-react";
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

export type ProgramFormItem = {
  exerciseId: string;
  workSec: number | null;
  pauseBeforeSec: number | null;
  customTiming: boolean;
};

export type ProgramFormInitial = {
  id: string;
  name: string;
  prepareSec: number;
  workSec: number;
  restSec: number;
  items: ProgramFormItem[];
} | null;

type ItemState = {
  key: string;
  exerciseId: string;
  workSec: number;
  pauseBeforeSec: number;
  customTiming: boolean;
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
    DUPLICATE: dict.errors.duplicate,
    NOT_FOUND: dict.errors.notFound,
    GENERIC: dict.errors.generic,
  };
  return map[code] ?? dict.errors.generic;
}

function makeKey() {
  return `item-${Date.now()}-${Math.random().toString(36).slice(2, 8)}`;
}

export function ProgramForm({
  locale,
  exercises,
  initial,
}: {
  locale: "ru" | "en";
  exercises: ExerciseOption[];
  initial: ProgramFormInitial;
}) {
  const { dict } = useI18n();
  const [state, action, pending] = useActionState<ProgramFormState, FormData>(
    saveProgramAction,
    {},
  );

  const [name, setName] = useState(initial?.name ?? "");
  const [prepareSec, setPrepareSec] = useState(initial?.prepareSec ?? 3);
  const [workSec, setWorkSec] = useState(initial?.workSec ?? 20);
  const [restSec, setRestSec] = useState(initial?.restSec ?? 10);
  const [items, setItems] = useState<ItemState[]>(() => {
    if (initial?.items.length) {
      return initial.items.map((item, index) => ({
        key: makeKey(),
        exerciseId: item.exerciseId,
        workSec: item.workSec ?? initial.workSec,
        pauseBeforeSec:
          item.pauseBeforeSec ?? (index === 0 ? initial.prepareSec : initial.restSec),
        customTiming: item.customTiming,
      }));
    }
    return [
      {
        key: makeKey(),
        exerciseId: "",
        workSec: initial?.workSec ?? 20,
        pauseBeforeSec: initial?.prepareSec ?? 3,
        customTiming: false,
      },
    ];
  });

  const byId = useMemo(
    () => new Map(exercises.map((exercise) => [exercise.id, exercise])),
    [exercises],
  );

  function effective(item: ItemState, index: number) {
    return {
      work: item.customTiming ? item.workSec : workSec,
      pause: item.customTiming
        ? item.pauseBeforeSec
        : index === 0
          ? prepareSec
          : restSec,
    };
  }

  function updateItem(index: number, patch: Partial<ItemState>) {
    setItems((current) =>
      current.map((item, position) => (position === index ? { ...item, ...patch } : item)),
    );
  }

  function addItem(after?: number) {
    const source = after != null ? items[after] : null;
    const next: ItemState = source
      ? { ...source, key: makeKey() }
      : {
          key: makeKey(),
          exerciseId: "",
          workSec,
          pauseBeforeSec: items.length === 0 ? prepareSec : restSec,
          customTiming: false,
        };
    setItems((current) => {
      if (after == null) return [...current, next];
      const copy = [...current];
      copy.splice(after + 1, 0, next);
      return copy;
    });
  }

  function removeItem(index: number) {
    setItems((current) => current.filter((_, position) => position !== index));
  }

  const itemsJson = JSON.stringify(
    items.map((item, index) => {
      const timing = effective(item, index);
      return {
        exerciseId: item.exerciseId,
        customTiming: item.customTiming,
        workSec: item.customTiming ? timing.work : null,
        pauseBeforeSec: item.customTiming ? timing.pause : null,
      };
    }),
  );

  const totalDuration = items.reduce((sum, item, index) => {
    const timing = effective(item, index);
    return sum + timing.work + timing.pause;
  }, 0);

  const itemSizes = items.map((item) =>
    item.exerciseId ? byId.get(item.exerciseId)?.mediaSize ?? 0 : 0,
  );
  const roundOverLimit = itemSizes.some((size) => size > ROUND_LIMIT);
  const totalMedia = [...new Set(items.map((item) => item.exerciseId).filter(Boolean))].reduce(
    (sum, id) => sum + (byId.get(id)?.mediaSize ?? 0),
    0,
  );
  const totalOverLimit = totalMedia > PACKAGE_LIMIT;
  const canSubmit =
    name.trim().length >= 2 &&
    items.length >= 1 &&
    items.every((item) => Boolean(item.exerciseId)) &&
    !roundOverLimit &&
    !totalOverLimit &&
    !pending;

  return (
    <form action={action} className="space-y-6">
      <input type="hidden" name="locale" value={locale} />
      {initial ? <input type="hidden" name="id" value={initial.id} /> : null}
      <input type="hidden" name="itemsJson" value={itemsJson} />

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
        {(
          [
            ["prepareSec", dict.program.prepare, prepareSec, setPrepareSec, 0, 30],
            ["workSec", dict.program.work, workSec, setWorkSec, 1, 3600],
            ["restSec", dict.program.rest, restSec, setRestSec, 0, 3600],
          ] as const
        ).map(([field, label, value, setter, min, max]) => (
          <label
            key={field}
            className="card p-4 text-xs font-semibold uppercase tracking-wide text-muted"
          >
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
      </div>

      <div className="card overflow-hidden">
        <div className="flex flex-wrap items-center justify-between gap-3 border-b border-border px-4 py-3">
          <div>
            <p className="text-xs font-semibold uppercase tracking-wide text-muted">
              {dict.program.itemsTitle}
            </p>
            <p className="mt-0.5 text-xs text-muted">
              {dict.program.budgetLimit} · {Math.floor(totalDuration / 60)}:
              {String(totalDuration % 60).padStart(2, "0")}
            </p>
          </div>
          <div className="flex items-center gap-2">
            <span
              className={`rounded-full border px-3 py-1 text-xs font-semibold ${
                totalOverLimit
                  ? "border-accent/40 bg-accent-soft text-accent"
                  : "border-border bg-surface-2 text-muted"
              }`}
            >
              {formatBytes(totalMedia)} / 10 MB
            </span>
            <button
              type="button"
              onClick={() => addItem()}
              className="inline-flex items-center gap-1 rounded-full border border-border px-3 py-1.5 text-xs text-muted hover:text-foreground"
            >
              <Plus className="size-3.5" />
              {dict.program.addItem}
            </button>
          </div>
        </div>

        <div className="divide-y divide-border">
          {items.map((item, index) => {
            const exercise = item.exerciseId ? byId.get(item.exerciseId) : null;
            const size = exercise?.mediaSize ?? 0;
            const over = size > ROUND_LIMIT;
            const timing = effective(item, index);
            return (
              <div key={item.key} className="grid gap-3 px-4 py-4 lg:grid-cols-[40px_1fr_auto]">
                <span className="display text-sm font-semibold text-muted">
                  {String(index + 1).padStart(2, "0")}
                </span>

                <div className="space-y-2">
                  <select
                    value={item.exerciseId}
                    onChange={(event) =>
                      updateItem(index, { exerciseId: event.target.value })
                    }
                    className="h-11 w-full rounded-xl border border-border bg-background px-3 text-sm outline-none focus:border-accent/60"
                  >
                    <option value="">{dict.program.chooseExercise}</option>
                    {exercises.map((option) => (
                      <option key={option.id} value={option.id}>
                        {option.name} · {formatBytes(option.mediaSize)}
                        {option.visibility === "PRIVATE"
                          ? ` · ${dict.common.private}`
                          : ""}
                      </option>
                    ))}
                  </select>

                  <div className="flex flex-wrap items-center gap-2 text-xs text-muted">
                    <span>
                      {dict.program.workShort}:{" "}
                      <span className="text-foreground">
                        {item.customTiming ? (
                          <input
                            type="number"
                            min={1}
                            max={3600}
                            value={item.workSec}
                            onChange={(event) =>
                              updateItem(index, { workSec: Number(event.target.value) })
                            }
                            className="w-20 rounded-lg border border-border bg-background px-2 py-1 text-sm text-foreground outline-none focus:border-accent/60"
                          />
                        ) : (
                          `${workSec} с`
                        )}
                      </span>
                    </span>
                    <span>
                      {index === 0 ? dict.program.prepareBefore : dict.program.restBefore}:{" "}
                      <span className="text-foreground">
                        {item.customTiming ? (
                          <input
                            type="number"
                            min={0}
                            max={3600}
                            value={item.pauseBeforeSec}
                            onChange={(event) =>
                              updateItem(index, {
                                pauseBeforeSec: Number(event.target.value),
                              })
                            }
                            className="w-20 rounded-lg border border-border bg-background px-2 py-1 text-sm text-foreground outline-none focus:border-accent/60"
                          />
                        ) : (
                          `${timing.pause} с`
                        )}
                      </span>
                    </span>
                    <label className="ml-1 inline-flex cursor-pointer items-center gap-1.5">
                      <input
                        type="checkbox"
                        checked={item.customTiming}
                        onChange={(event) => {
                          const enabled = event.target.checked;
                          updateItem(index, {
                            customTiming: enabled,
                            ...(enabled
                              ? {
                                  workSec: timing.work,
                                  pauseBeforeSec: timing.pause,
                                }
                              : {}),
                          });
                        }}
                        className="accent-[var(--accent)]"
                      />
                      {dict.program.customTiming}
                    </label>
                  </div>
                </div>

                <div className="flex items-start gap-1">
                  <span
                    className={`mr-2 whitespace-nowrap text-xs ${over ? "text-accent" : "text-muted"}`}
                  >
                    {exercise ? `${formatBytes(size)} / 1 MB` : "—"}
                  </span>
                  <button
                    type="button"
                    onClick={() => addItem(index)}
                    title={dict.program.repeatItem}
                    aria-label={dict.program.repeatItem}
                    className="grid size-9 place-items-center rounded-full border border-border text-muted hover:text-foreground"
                  >
                    <Copy className="size-4" />
                  </button>
                  <button
                    type="button"
                    onClick={() => removeItem(index)}
                    title={dict.program.removeItem}
                    aria-label={dict.program.removeItem}
                    className="grid size-9 place-items-center rounded-full border border-border text-muted hover:text-accent"
                  >
                    <Trash2 className="size-4" />
                  </button>
                </div>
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

      <div className="flex flex-wrap items-center gap-3">
        <button
          type="submit"
          disabled={!canSubmit}
          className="flex flex-1 items-center justify-center gap-2 rounded-full bg-accent px-5 py-3 text-sm font-semibold text-black transition hover:brightness-110 disabled:opacity-50"
        >
          {pending ? <Loader2 className="size-4 animate-spin" /> : <Save className="size-4" />}
          {initial ? dict.program.saveEdit : dict.program.save}
        </button>
        <Link
          href={initial ? `/${locale}/programs/${initial.id}` : `/${locale}`}
          className="text-xs text-muted hover:text-foreground"
        >
          {dict.common.cancel}
        </Link>
      </div>
    </form>
  );
}
