"use client";

import { useActionState, useState } from "react";
import { Flag, Star } from "lucide-react";
import { useI18n } from "@/i18n/provider";
import {
  rateExerciseAction,
  reportExerciseAction,
  type InteractionState,
} from "@/actions/interactions";

function errorText(code: string | undefined, dict: ReturnType<typeof useI18n>["dict"]) {
  if (!code) return "";
  const map: Record<string, string> = {
    VERIFY_REQUIRED: dict.errors.verifyRequired,
    RATING_RANGE: dict.errors.ratingRange,
    RATE_OWN: dict.errors.rateOwn,
    REPORT_OWN: dict.errors.reportOwn,
    NOT_FOUND: dict.errors.notFound,
    PROFANITY: dict.errors.profanity,
    INVALID: dict.errors.invalid,
    GENERIC: dict.errors.generic,
  };
  return map[code] ?? dict.errors.generic;
}

export function RatingForm({
  exerciseId,
  initialStars,
  canRate,
}: {
  exerciseId: string;
  initialStars: number;
  canRate: boolean;
}) {
  const { dict } = useI18n();
  const [state, action, pending] = useActionState<InteractionState, FormData>(
    rateExerciseAction,
    {},
  );
  const [stars, setStars] = useState(initialStars);

  if (!canRate) return null;

  return (
    <form action={action} className="space-y-2">
      <input type="hidden" name="exerciseId" value={exerciseId} />
      <input type="hidden" name="stars" value={stars} />
      <p className="text-[11px] font-semibold uppercase tracking-wide text-muted">
        {initialStars ? dict.exercise.yourRating : dict.exercise.rate}
      </p>
      <div className="flex items-center gap-1.5">
        {[1, 2, 3, 4, 5].map((value) => (
          <button
            key={value}
            type="button"
            onClick={() => setStars(value)}
            className="rounded-full p-1 text-accent transition hover:scale-110"
            aria-label={`${value}`}
          >
            <Star
              className="size-6"
              fill={value <= stars ? "currentColor" : "none"}
              strokeWidth={1.6}
            />
          </button>
        ))}
        <button
          type="submit"
          disabled={pending || stars < 1}
          className="ml-2 rounded-full bg-accent px-3 py-1.5 text-xs font-semibold text-black disabled:opacity-50"
        >
          {dict.exercise.rate}
        </button>
      </div>
      {state.error ? <p className="text-xs text-accent">{errorText(state.error, dict)}</p> : null}
      {state.ok ? <p className="text-xs text-success">{dict.exercise.ratingTitle} ✓</p> : null}
    </form>
  );
}

export function ReportForm({ exerciseId }: { exerciseId: string }) {
  const { dict } = useI18n();
  const [open, setOpen] = useState(false);
  const [state, action, pending] = useActionState<InteractionState, FormData>(
    reportExerciseAction,
    {},
  );

  return (
    <>
      <button
        type="button"
        onClick={() => setOpen(true)}
        className="inline-flex items-center gap-1.5 text-xs text-muted transition hover:text-accent"
      >
        <Flag className="size-3.5" />
        {dict.exercise.report}
      </button>

      {open ? (
        <div className="fixed inset-0 z-50 grid place-items-center bg-black/70 p-4">
          <div className="card w-full max-w-md p-5">
            <h3 className="display text-lg font-semibold">{dict.exercise.reportTitle}</h3>
            {state.ok ? (
              <>
                <p className="mt-3 text-sm text-success">{dict.exercise.reportSent}</p>
                <button
                  type="button"
                  onClick={() => setOpen(false)}
                  className="mt-5 w-full rounded-full border border-border py-2.5 text-sm"
                >
                  {dict.common.cancel}
                </button>
              </>
            ) : (
              <form action={action} className="mt-4 space-y-3">
                <input type="hidden" name="exerciseId" value={exerciseId} />
                <label className="block text-xs text-muted">
                  {dict.exercise.reportReason}
                  <input
                    name="reason"
                    required
                    maxLength={80}
                    className="mt-1 h-10 w-full rounded-xl border border-border bg-background px-3 text-sm text-foreground outline-none focus:border-accent/60"
                  />
                </label>
                <label className="block text-xs text-muted">
                  {dict.exercise.reportComment}
                  <textarea
                    name="comment"
                    maxLength={500}
                    rows={3}
                    className="mt-1 w-full rounded-xl border border-border bg-background p-3 text-sm text-foreground outline-none focus:border-accent/60"
                  />
                </label>
                {state.error ? (
                  <p className="text-xs text-accent">{errorText(state.error, dict)}</p>
                ) : null}
                <div className="flex gap-2">
                  <button
                    type="button"
                    onClick={() => setOpen(false)}
                    className="flex-1 rounded-full border border-border py-2.5 text-sm"
                  >
                    {dict.common.cancel}
                  </button>
                  <button
                    type="submit"
                    disabled={pending}
                    className="flex-1 rounded-full bg-accent py-2.5 text-sm font-semibold text-black disabled:opacity-50"
                  >
                    {dict.exercise.report}
                  </button>
                </div>
              </form>
            )}
          </div>
        </div>
      ) : null}
    </>
  );
}
