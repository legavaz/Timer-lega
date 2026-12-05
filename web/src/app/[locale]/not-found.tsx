import Link from "next/link";

export default function NotFound() {
  return (
    <div className="mx-auto flex max-w-md flex-col items-center px-4 py-24 text-center">
      <p className="display text-6xl font-semibold text-accent">404</p>
      <h1 className="display mt-4 text-2xl font-semibold">
        Страница не найдена · Page not found
      </h1>
      <div className="mt-6 flex gap-2">
        <Link
          href="/ru"
          className="rounded-full bg-accent px-5 py-3 text-sm font-semibold text-black"
        >
          На главную
        </Link>
        <Link
          href="/en"
          className="rounded-full border border-border px-5 py-3 text-sm text-muted"
        >
          Home
        </Link>
      </div>
    </div>
  );
}
