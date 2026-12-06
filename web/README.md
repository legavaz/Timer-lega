# Timer lega — веб-библиотека упражнений

Next.js + PostgreSQL приложение для публичной библиотеки упражнений:
регистрация, публичные и приватные упражнения, теги, оценки, конструктор
программ и экспорт `.timerprog` для Android-приложения.

## Что умеет

- регистрация по email/паролю с подтверждением email;
- публичные и приватные упражнения;
- теги: назначение, группа мышц, оборудование, сложность, свободные теги;
- оценки 1–5, одна оценка на пользователя, автор не голосует за своё;
- жалобы и автоскрытие после 3 жалоб;
- конструктор программы: подготовка, работа, отдых, раунды, упражнение на раунд;
- бюджет 1 МБ на раунд и 10 МБ на пакет;
- экспорт `.timerprog` (ZIP: `program.json` + `media/`), совместимый с приложением 1.3;
- интерфейс RU/EN, контент — на языке автора;
- загрузка картинок и GIF: картинки до 1024 px, WebP ~200 КБ, GIF до 1 МБ;
- вставка картинок из буфера обмена (Ctrl+V / ⌘V).

## Быстрый старт

Нужны Node.js 22+, PostgreSQL 16.

```bash
cd web
cp .env.example .env
# заполнить DATABASE_URL, AUTH_SECRET, ADMIN_EMAIL/ADMIN_PASSWORD
npm install
npx prisma migrate dev --name init
npm run db:seed
npm run dev
```

Открыть http://localhost:3000/ru.

Для локальной проверки email без Resend ссылка печатается в консоль
`npm run dev`.

## Переменные окружения

| Переменная | Назначение |
|---|---|
| `DATABASE_URL` | PostgreSQL |
| `AUTH_SECRET` | секрет Auth.js, длинная случайная строка |
| `AUTH_URL` / `NEXT_PUBLIC_APP_URL` | публичный адрес сайта |
| `RESEND_API_KEY` | отправка писем; без него письма в консоль |
| `EMAIL_FROM` | отправитель |
| `S3_ENDPOINT`, `S3_BUCKET`, `S3_ACCESS_KEY_ID`, `S3_SECRET_ACCESS_KEY` | S3-хранилище; без них файлы в `./storage` |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD`, `ADMIN_NAME` | создание администратора в seed |

## Docker

```bash
cd web
cp .env.example .env
# заполнить AUTH_SECRET и ADMIN_*
docker compose up -d --build
```

Сайт: http://localhost:3000/ru. PostgreSQL и файлы сохраняются в volume.
Для production поставьте Caddy/Nginx с HTTPS перед контейнером.

## Формат `.timerprog`

ZIP-контейнер:

```text
program.json
media/<uuid>.webp
```

`program.json`:

- `schemaVersion: 1` — совместимость с приложением 1.3;
- `mediaOptimized: true`;
- `mediaByRound`: раунд, `Images`/`Gif`, интервал, файлы с SHA-256;
- `exercises`: необязательные метаданные для веба, приложение их игнорирует.

## Модерация

- словарь русских корней + нормализация текста;
- ссылки/контакты блокируются;
- без предварительной модерации;
- жалобы: после 3 открытых жалоб упражнение скрывается;
- админка `/ru/admin` или `/en/admin`: скрыть, удалить, вернуть.

## Ограничения

- видео не поддерживается;
- один GIF на упражнение (без статичных картинок одновременно);
- свободные теги общие для всех;
- reCAPTCHA/rate limit на регистрацию не включены — добавьте на production
  через reverse proxy/Redis.
