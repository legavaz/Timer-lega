# Timer lega — веб-библиотека упражнений

Публичный адрес и параметры production-стенда не публикуются в репозитории;
они хранятся локально в `local/ACCESS.md` (папка исключена из Git).

Next.js + PostgreSQL приложение для публичной библиотеки упражнений:
регистрация, публичные и приватные упражнения, теги, оценки, конструктор
программ и экспорт `.timerprog` для Android-приложения.

## Что умеет

- регистрация по email/паролю с подтверждением email;
- публичные и приватные упражнения;
- теги: назначение, группа мышц, оборудование, сложность;
- оценки 1–5, одна оценка на пользователя, автор не голосует за своё;
- жалобы и автоскрытие после 3 жалоб;
- конструктор программы: линейный список упражнений, общие тайминги и
  индивидуальные переопределения по упражнению;
- редактирование программ;
- бюджет 1 МБ на упражнение и 10 МБ на пакет;
- экспорт `.timerprog` (ZIP: `program.json` + `media/`), совместимый с приложением 1.3+;
- интерфейс RU/EN, контент — на языке автора;
- загрузка картинок и GIF: картинки приводятся к 1024×768 (4:3) с прозрачными
  полями, WebP ~200 КБ, GIF до 1 МБ;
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
| `DATABASE_URL` | PostgreSQL (локальный запуск без Docker) |
| `AUTH_SECRET` | секрет Auth.js, длинная случайная строка |
| `AUTH_URL` / `NEXT_PUBLIC_APP_URL` | публичный адрес сайта |
| `RESEND_API_KEY` | отправка писем; без него письма в консоль |
| `EMAIL_FROM` | отправитель |
| `S3_ENDPOINT`, `S3_BUCKET`, `S3_ACCESS_KEY_ID`, `S3_SECRET_ACCESS_KEY` | S3-хранилище; без них файлы в `./storage` |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD`, `ADMIN_NAME` | создание администратора в seed |
| `POSTGRES_USER`, `POSTGRES_PASSWORD`, `POSTGRES_DB` | база для docker compose |
| `POSTGRES_PORT` | порт базы на хосте (по умолчанию 5434) |
| `PGDATA_DIR` | внешняя папка для данных PostgreSQL; пусто = volume `pgdata` |
| `MEDIA_DIR` | внешняя папка для картинок; пусто = `./storage` |

## Docker

```bash
cd web
cp .env.example .env
# заполнить AUTH_SECRET, ADMIN_*, POSTGRES_PASSWORD
docker compose up -d --build
```

Что происходит при старте:

1. `db` — PostgreSQL 16, данные в volume `pgdata`;
2. `migrate` — применяет миграции Prisma и создаёт теги/админа, затем завершается;
3. `web` — Next.js standalone на порту 3000, стартует только после успешного
   `migrate`.

Сайт: http://localhost:3000/ru. Для production поставьте Caddy/Nginx с HTTPS
перед контейнером и укажите `AUTH_URL` / `NEXT_PUBLIC_APP_URL` с доменом.

Полезные команды:

```bash
docker compose ps
docker compose logs -f web
docker compose logs migrate
docker compose up -d --build        # пересобрать после изменений
docker compose down                 # остановить, данные сохраняются
docker compose down -v              # ОПАСНО: удаляет volume с базой
```

### Внешние папки для данных

Да, данные можно хранить в обычных папках на хосте — через bind mount.
В `.env`:

```env
# Windows
MEDIA_DIR=D:/timer/data/media
PGDATA_DIR=D:/timer/data/postgres

# Linux
MEDIA_DIR=/srv/timer/data/media
PGDATA_DIR=/srv/timer/data/postgres
```

Ограничения:

- **Картинки (`MEDIA_DIR`)** — bind mount работает везде, это лучший вариант
  для простого бэкапа. На Linux папка должна быть доступна пользователю
  контейнера (uid 1001): `sudo chown -R 1001:1001 /srv/timer/data/media`.
- **PostgreSQL (`PGDATA_DIR`)** — на Linux работает, но папку нужно отдать
  пользователю postgres: `sudo chown -R 70:70 /srv/timer/data/postgres`
  (в образе `postgres:16-alpine` это uid 70). На Windows bind mount для PGDATA
  часто падает из-за прав и медленный, поэтому там надёжнее оставить
  именованный volume `pgdata`.
- Альтернатива для картинок — S3-хранилище (переменные `S3_*`), тогда
  `MEDIA_DIR` вообще не нужен.

Папка `pgdata` создаётся Docker'ом; пустую папку на хосте для PGDATA
указывать можно, но не кладите туда существующие файлы.

### Резервные копии

Автоматический бэкап: `web/scripts/backup.sh` (запускается на сервере).

Что кладёт в `BACKUP_ROOT/<YYYY-MM-DD>/`:

- `database.sql.gz` — дамп PostgreSQL (plain SQL, gzip);
- `media.tar.gz` — содержимое `MEDIA_DIR`;
- `manifest.json` — дата, git-коммит, версия PostgreSQL, счётчики, SHA-256;
- `RESTORE.md` — пошаговое восстановление;
- `env.example` — шаблон окружения без секретов;
- `SHA256SUMS` — контрольные суммы.

Рядом создаётся архив `timer-lega-backup-<YYYY-MM-DD>.tar.gz`.
По умолчанию хранятся последние 7 дней (`KEEP_DAYS`).

```bash
cd web
BACKUP_ROOT=/var/backups/timer-lega KEEP_DAYS=7 bash scripts/backup.sh
```

Пример cron (ежедневно в 03:00):

```cron
0 3 * * * BACKUP_ROOT=/var/backups/timer-lega KEEP_DAYS=7 /bin/bash /path/to/web/scripts/backup.sh >> /var/backups/timer-lega/cron.log 2>&1
```

Ручной дамп для отладки:

```bash
# база
docker compose exec -T db pg_dump -U timer -d timer_lega > backup.sql
docker compose exec -T db psql -U timer -d timer_lega < backup.sql

# картинки (если MEDIA_DIR=./storage)
tar -czf media.tgz storage
```

### Перенос текущей локальной базы в Docker

```bash
# 1. Дамп локальной базы (порт 5433)
pg_dump "postgresql://timer:timer@localhost:5433/timer_lega" > local.sql

# 2. Поднять только базу
docker compose up -d db

# 3. Залить дамп (порт хоста по умолчанию 5434)
docker compose exec -T db psql -U timer -d timer_lega < local.sql

# 4. Запустить остальное
docker compose up -d
```

Файлы картинок переносятся копированием `web/storage` в `MEDIA_DIR`.


## Формат `.timerprog`

ZIP-контейнер:

```text
program.json
media/<uuid>.webp
```

`program.json`:

- `schemaVersion: 2` — линейная программа с упражнениями и паузами;
- `mediaOptimized: true`;
- `defaults`: общие `prepareSec`, `workSec`, `restSec`;
- `exercises`: справочник упражнений (`id`, `name`, `description`,
  `mediaIntervalSec`, `tags`, `media` с SHA-256);
- `items`: порядок упражнений (`exerciseId`, `workSec`, `pauseBeforeSec`,
  `customTiming`).

Старые файлы `schemaVersion: 1` приложение импортирует и конвертирует в новую
модель. Программы без индивидуальных таймингов веб экспортирует как v1
(совместимо с 1.3/1.4), программы с индивидуальными таймингами — как v2
(приложение 1.5+).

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
- квоты хранилища: **100 МБ на пользователя**, **10 ГБ общий бюджет**
  (PostgreSQL + медиа, бэкапы не входят); расход виден в «Моём»;
- reCAPTCHA/rate limit на регистрацию не включены — добавьте на production
  через reverse proxy/Redis.
