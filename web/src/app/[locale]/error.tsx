"use client";

import { useEffect } from "react";

export default function ErrorPage({
  error,
  reset,
}: {
  error: Error & { digest?: string };
  reset: () => void;
}) {
  useEffect(() => {
    console.error(error);
  }, [error]);

  return (
    <div className="mx-auto flex max-w-md flex-col items-center px-4 py-24 text-center">
      <p className="display text-2xl font-semibold">Что-то пошло не так</p>
      <p className="mt-2 text-sm text-muted">Попробуйте обновить страницу.</p>
      <button
        onClick={reset}
        className="mt-6 rounded-full bg-accent px-5 py-3 text-sm font-semibold text-black"
      >
        Повторить
      </button>
    </div>
  );
}
