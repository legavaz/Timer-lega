#!/usr/bin/env bash
# Ежедневный бэкап Timer lega: PostgreSQL + медиа + манифест + инструкция.
# Запускается на сервере (cron) или вручную. Секретов в бэкап не кладёт.
#
# Переменные окружения:
#   BACKUP_ROOT  — куда складывать (по умолчанию ~/timer-backups)
#   KEEP_DAYS    — сколько дней хранить (по умолчанию 7)
#   --if-missing — не пересоздавать бэкап за сегодня, если он уже есть

set -euo pipefail

PROJECT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
BACKUP_ROOT="${BACKUP_ROOT:-$HOME/timer-backups}"
KEEP_DAYS="${KEEP_DAYS:-7}"
IF_MISSING=0
for arg in "$@"; do
  case "$arg" in
    --if-missing) IF_MISSING=1 ;;
    *) echo "unknown argument: $arg" >&2; exit 2 ;;
  esac
done

if [[ ! -f "$PROJECT_DIR/.env" ]]; then
  echo "no .env in $PROJECT_DIR" >&2
  exit 1
fi

set -a
# shellcheck disable=SC1091
source "$PROJECT_DIR/.env"
set +a

DB_USER="${POSTGRES_USER:-timer}"
DB_NAME="${POSTGRES_DB:-timer_lega}"
MEDIA_DIR="${MEDIA_DIR:-$PROJECT_DIR/storage}"
DATE="$(date +%Y-%m-%d)"
TIME="$(date +%H:%M:%S)"
DAY_DIR="$BACKUP_ROOT/$DATE"
ARCHIVE="$BACKUP_ROOT/timer-lega-backup-$DATE.tar.gz"

mkdir -p "$BACKUP_ROOT"

if [[ "$IF_MISSING" == "1" && -f "$DAY_DIR/manifest.json" ]]; then
  echo "$DAY_DIR"
  exit 0
fi

TMP_DIR="$(mktemp -d "$BACKUP_ROOT/.tmp-XXXXXX")"
trap 'rm -rf "$TMP_DIR"' EXIT

compose() {
  (cd "$PROJECT_DIR" && sudo -n docker compose "$@")
}

echo "[$TIME] database..."
compose exec -T db pg_dump \
  -U "$DB_USER" \
  -d "$DB_NAME" \
  --no-owner \
  --no-privileges \
  | gzip -9 > "$TMP_DIR/database.sql.gz"

echo "[$TIME] media..."
mkdir -p "$TMP_DIR/media"
if [[ -d "$MEDIA_DIR" ]]; then
  tar -czf "$TMP_DIR/media.tar.gz" -C "$MEDIA_DIR" .
else
  tar -czf "$TMP_DIR/media.tar.gz" -C "$TMP_DIR/media" .
fi
rmdir "$TMP_DIR/media"

echo "[$TIME] counts..."
COUNTS="$(compose exec -T db psql -U "$DB_USER" -d "$DB_NAME" -t -A -F, <<'SQL'
select
  (select count(*) from "User"),
  (select count(*) from "Exercise"),
  (select count(*) from "ExerciseMedia"),
  (select count(*) from "Program"),
  (select count(*) from "Rating"),
  (select count(*) from "Report");
SQL
)"
COUNTS="$(echo "$COUNTS" | tr -d '\r' | head -1)"
IFS=',' read -r USERS EXERCISES MEDIA_ROWS PROGRAMS RATINGS REPORTS <<< "$COUNTS"

PG_VERSION="$(compose exec -T db postgres --version 2>/dev/null | tr -d '\r' | head -1 || true)"
GIT_COMMIT="$(git -C "$PROJECT_DIR/.." rev-parse --short HEAD 2>/dev/null || echo unknown)"
MEDIA_FILES="$(find "$MEDIA_DIR" -type f 2>/dev/null | wc -l | tr -d ' ')"
MEDIA_BYTES="$(du -sb "$MEDIA_DIR" 2>/dev/null | cut -f1 || echo 0)"

cp "$PROJECT_DIR/.env.example" "$TMP_DIR/env.example" 2>/dev/null || true

cat > "$TMP_DIR/RESTORE.md" <<'RESTORE'
# Восстановление Timer lega из бэкапа

Бэкап содержит:

- `database.sql.gz` — дамп PostgreSQL (plain SQL, gzip);
- `media.tar.gz` — файлы картинок/GIF (содержимое `MEDIA_DIR`);
- `manifest.json` — дата, коммит, версия PostgreSQL, размеры, контрольные суммы;
- `SHA256SUMS` — контрольные суммы файлов;
- `env.example` — шаблон переменных окружения (без секретов).

## 1. Развернуть чистое приложение

```bash
git clone <repo> timer
cd timer/web
cp .env.example .env
# заполнить AUTH_SECRET, ADMIN_*, POSTGRES_*, MEDIA_DIR
sudo docker compose up -d db
```

## 2. Восстановить базу

Для пустой базы:

```bash
gunzip -c database.sql.gz | sudo docker compose exec -T db \
  psql -U "$POSTGRES_USER" -d "$POSTGRES_DB"
```

Если база уже существует и нужно заменить данные — сначала удалить схему:

```bash
sudo docker compose exec -T db psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" \
  -c 'drop schema public cascade; create schema public;'
```

Дамп снят с PostgreSQL 16 в формате plain SQL с `--no-owner --no-privileges`,
поэтому подходит для новой базы того же мажора без создания ролей.

## 3. Восстановить медиа

```bash
sudo mkdir -p "$MEDIA_DIR"
sudo tar -xzf media.tar.gz -C "$MEDIA_DIR"
sudo chown -R 1001:1001 "$MEDIA_DIR"
```

## 4. Запустить приложение

```bash
sudo docker compose up -d
```

Проверить: `docker compose ps`, затем открыть сайт и войти администратором.
Пароль администратора берётся из `.env` (`ADMIN_PASSWORD`), но существующая
учётная запись из дампа сохраняет свой прежний пароль.

## 5. Проверить целостность

```bash
sha256sum -c SHA256SUMS
```
RESTORE

echo "[$TIME] manifest..."
python3 - "$TMP_DIR" "$DATE" "$TIME" "$GIT_COMMIT" "$PG_VERSION" "$DB_USER" "$DB_NAME" \
  "$USERS" "$EXERCISES" "$MEDIA_ROWS" "$PROGRAMS" "$RATINGS" "$REPORTS" \
  "$MEDIA_FILES" "$MEDIA_BYTES" <<'PY'
import hashlib
import json
import os
import sys

tmp, date, created, commit, pg_version, db_user, db_name = sys.argv[1:8]
users, exercises, media_rows, programs, ratings, reports = map(int, sys.argv[8:14])
media_files, media_bytes = int(sys.argv[14]), int(sys.argv[15])

files = []
for name in sorted(os.listdir(tmp)):
    path = os.path.join(tmp, name)
    if not os.path.isfile(path):
        continue
    digest = hashlib.sha256()
    with open(path, "rb") as handle:
        for chunk in iter(lambda: handle.read(1024 * 1024), b""):
            digest.update(chunk)
    files.append({"name": name, "bytes": os.path.getsize(path), "sha256": digest.hexdigest()})

manifest = {
    "project": "timer-lega",
    "date": date,
    "createdAt": created,
    "gitCommit": commit,
    "postgresVersion": pg_version,
    "database": {
        "user": db_user,
        "name": db_name,
        "file": "database.sql.gz",
        "format": "plain SQL (pg_dump --no-owner --no-privileges), gzip",
    },
    "counts": {
        "users": users,
        "exercises": exercises,
        "exerciseMedia": media_rows,
        "programs": programs,
        "ratings": ratings,
        "reports": reports,
    },
    "media": {"files": media_files, "bytes": media_bytes, "archive": "media.tar.gz"},
    "files": files,
}
with open(os.path.join(tmp, "manifest.json"), "w", encoding="utf-8") as handle:
    json.dump(manifest, handle, ensure_ascii=False, indent=2)
    handle.write("\n")
PY

(
  cd "$TMP_DIR"
  sha256sum database.sql.gz media.tar.gz manifest.json RESTORE.md > SHA256SUMS
)

rm -rf "$DAY_DIR"
mv "$TMP_DIR" "$DAY_DIR"
trap - EXIT

echo "[$TIME] archive..."
tar -czf "$ARCHIVE" -C "$DAY_DIR" .

echo "[$TIME] retention ${KEEP_DAYS}d..."
find "$BACKUP_ROOT" -maxdepth 1 -type d -name '[0-9][0-9][0-9][0-9]-[0-9][0-9]-[0-9][0-9]' \
  -mtime "+$((KEEP_DAYS - 1))" -exec rm -rf {} +
find "$BACKUP_ROOT" -maxdepth 1 -type f -name 'timer-lega-backup-*.tar.gz' \
  -mtime "+$((KEEP_DAYS - 1))" -delete

echo "$DAY_DIR"
