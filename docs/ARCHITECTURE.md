# Архитектура Timer lega

Функциональная схема компонентов: Android-приложение, веб-библиотека,
инфраструктура развёртывания, информационные потоки, порты и форматы обмена.

Документ описывает то, что реально реализовано в репозитории и развёрнуто
сейчас.

> В документе все внутренние адреса, домены и пути обезличены. Реальные
> параметры production-стенда хранятся в `local/ACCESS.md` и в репозиторий
> не попадают.

Растровые версии схем: [контекст](architecture-context.png),
[развёртывание](architecture-deployment.png), [веб](architecture-web.png),
[Android](architecture-android.png), [данные](architecture-data.png).

---

## 1. Крупная картина

```text
                    ┌──────────────────────────────┐
                    │        Интернет              │
                    │  браузер / телефон / ПК      │
                    └──────────────┬───────────────┘
                                   │ HTTPS 443
                    ┌──────────────▼───────────────┐
                    │ Keenetic Ultra + KeenDNS     │
                    │ SSL, проксирование           │
                    │ timer.example.com  │
                    └──────────────┬───────────────┘
                                   │ HTTP 8090
        ┌──────────────────────────▼──────────────────────────┐
        │ Ubuntu Server 192.168.1.x                           │
        │                                                      │
        │  ┌────────────────────┐      ┌────────────────────┐  │
        │  │ web (Docker)       │      │ db (Docker)        │  │
        │  │ Next.js :3000      │─────▶│ PostgreSQL 16      │  │
        │  │ Auth.js, Prisma    │ 5432 │ :5432              │  │
        │  │ Sharp, JSZip       │      └─────────┬──────────┘  │
        │  └─────────┬──────────┘                │             │
        │            │ файлы                      │ данные      │
        │  ┌─────────▼──────────┐      ┌─────────▼──────────┐  │
        │  │ MEDIA_DIR          │      │ PGDATA_DIR         │  │
        │  │ /srv/timer/...     │      │ /srv/timer/...     │  │
        │  └────────────────────┘      └────────────────────┘  │
        └──────────────────────────────────────────────────────┘

        Android 1.5 (офлайн)  ── .timerprog (ZIP) ──  Веб-экспорт
        Room, файлы, Vosk, TTS, foreground-сервис
```

---

## 2. Контекстная схема

```mermaid
flowchart LR
    U["Пользователь<br/>браузер"]
    A["Android 1.5<br/>офлайн-таймер"]
    K["Keenetic KeenDNS<br/>HTTPS + прокси"]
    W["Веб-приложение<br/>Next.js"]
    DB[("PostgreSQL 16")]
    FS[("Файлы медиа")]
    R["Resend API<br/>опционально"]
    S3["S3-хранилище<br/>опционально"]
    G["GitHub Releases<br/>APK"]

    U -->|"HTTPS 443"| K
    K -->|"HTTP 8090"| W
    W -->|"TCP 5432"| DB
    W -->|"локально / S3"| FS
    W -.->|"HTTPS 443<br/>письма"| R
    W -.->|"HTTPS 443<br/>если настроен"| S3
    A -->|"открыть страницу релизов"| G
    A -.->|"ручной обмен<br/>.timerprog"| U
    U -.->|"скачать / загрузить<br/>.timerprog"| A
```

Приложение не ходит в веб-API автоматически: обмен программами пока ручной,
через файл `.timerprog` (скачал на сайте — импортировал в приложении).

---

## 3. Развёртывание и порты

```mermaid
flowchart TB
    subgraph NET["Интернет"]
        USER["Браузер"]
    end

    subgraph ROUTER["Keenetic Ultra"]
        KD["KeenDNS<br/>timer.example.com<br/>SSL"]
    end

    subgraph VM["Ubuntu Server 192.168.1.x"]
        subgraph DOCKER["Docker network timer-lega_default"]
            WEB["timer-lega-web-1<br/>Next.js standalone<br/>:3000"]
            DB["timer-lega-db-1<br/>PostgreSQL 16<br/>:5432"]
            MIG["timer-lega-migrate-1<br/>prisma migrate + seed<br/>одноразовый"]
        end
        MEDIA[("MEDIA_DIR<br/>/srv/timer-data/media")]
        PGDATA[("PGDATA_DIR<br/>/srv/timer-data/postgres")]
        HOST["Host-порты:<br/>8090 → web:3000<br/>127.0.0.1:5434 → db:5432"]
    end

    USER -->|"443 HTTPS"| KD
    KD -->|"8090 HTTP"| HOST
    HOST --> WEB
    WEB -->|"5432"| DB
    WEB --> MEDIA
    DB --> PGDATA
    MIG -->|"миграции и seed"| DB
```

### Порты и протоколы

| Компонент | Порт | Протокол | Доступ |
|---|---|---|---|
| KeenDNS | 443 | HTTPS | из интернета |
| Ubuntu host → web | 8090 | HTTP | LAN + KeenDNS |
| web-контейнер | 3000 | HTTP | только Docker network |
| PostgreSQL (контейнер) | 5432 | TCP | только Docker network |
| PostgreSQL (host) | 5434 | TCP | только `127.0.0.1` |
| SSH сервера | 22 | SSH | LAN |
| Локальная разработка | 3000 | HTTP | localhost |
| Локальный PostgreSQL | 5433 | TCP | localhost |
| Resend / S3 | 443 | HTTPS | исходящий |
| Android | — | — | офлайн, портов не слушает |

Ограничение Keenetic Cloud: поддерживаются только фиксированные порты
(HTTP: 80, 81, 280, 591, 777, 5080, 8080, 8090, 65080). Поэтому сайт
опубликован на 8090.

---

## 4. Веб-приложение: компоненты

```mermaid
flowchart TB
    subgraph CLIENT["Браузер"]
        PAGES["Страницы RU/EN<br/>библиотека, упражнение,<br/>программа, кабинет"]
        FORMS["Формы<br/>React 19"]
    end

    subgraph NEXT["Next.js 16 standalone"]
        ROUTER["App Router<br/>SSR + RSC"]
        ACTIONS["Server Actions<br/>аккаунт, упражнения,<br/>оценки, жалобы,<br/>программы, админ"]
        API["API routes"]
        AUTH["Auth.js v5<br/>Credentials + JWT"]
        VALID["Zod + проверки<br/>лимиты, роли"]
        MOD["Модерация<br/>мат, ссылки"]
        IMG["Sharp<br/>1024×768 WebP,<br/>без EXIF"]
        ZIP["JSZip<br/>.timerprog"]
        STORE["Storage adapter<br/>local / S3"]
        PRISMA["Prisma Client"]
    end

    subgraph DATA["Данные"]
        PG[("PostgreSQL")]
        MEDIA[("MEDIA_DIR<br/>или S3")]
        MAIL["Resend<br/>или console"]
    end

    PAGES --> ROUTER
    FORMS -->|"POST FormData"| ACTIONS
    ROUTER -->|"GET /api/media/:id"| API
    ROUTER --> PRISMA
    ACTIONS --> AUTH
    ACTIONS --> VALID
    ACTIONS --> MOD
    ACTIONS --> IMG
    ACTIONS --> STORE
    ACTIONS --> PRISMA
    ACTIONS --> MAIL
    API --> AUTH
    API --> PRISMA
    API --> STORE
    API --> ZIP
    PRISMA --> PG
    IMG --> STORE
    ZIP --> STORE
    STORE --> MEDIA
```

### Маршруты

| Маршрут | Назначение |
|---|---|
| `/[locale]` | публичная библиотека, фильтры, поиск |
| `/[locale]/exercises/[id]` | карточка упражнения, оценки, жалобы |
| `/[locale]/exercises/new`, `.../edit` | конструктор упражнения |
| `/[locale]/programs/new`, `/[locale]/programs/[id]` | конструктор и предпросмотр программы |
| `/[locale]/my` | свои упражнения и программы |
| `/[locale]/admin` | жалобы, скрытие/восстановление |
| `/login`, `/register`, `/verify`, `/forgot`, `/reset` | аккаунт |
| `/api/auth/[...nextauth]` | Auth.js |
| `/api/media/[id]` | выдача медиа с проверкой доступа |
| `/api/programs/[id]/export` | сборка `.timerprog` |

### Ответственности

| Компонент | Что делает |
|---|---|
| Auth.js | email/пароль, JWT-сессия, роли `USER`/`ADMIN` |
| Zod + actions | валидация форм, лимиты, проверка владельца |
| Модерация | словарь мата, блокировка ссылок, 3 жалобы → `HIDDEN` |
| Sharp | 1024×768, 4:3, прозрачные поля, WebP ~200 КБ, без EXIF |
| Storage | локальная папка или S3-совместимое хранилище |
| JSZip | `program.json` + `media/*`, SHA-256, лимит 10 МБ |
| Prisma | доступ к PostgreSQL |

---

## 5. Android-приложение: компоненты

```mermaid
flowchart TB
    subgraph UI["Compose UI"]
        TIMER["TimerScreen<br/>портрет / ландшафт"]
        LIB["LibraryScreen"]
        EDIT["EditorScreen"]
        EXL["ExerciseListScreen"]
        EXE["ExerciseEditorScreen"]
        SET["SettingsScreen"]
        ONB["Onboarding / WakeWord"]
    end

    subgraph VM["ViewModels"]
        TVM["TimerViewModel"]
        LVM["LibraryViewModel"]
        EVM["EditorViewModel"]
        XVM["ExerciseListViewModel<br/>ExerciseEditorViewModel"]
        SVM["SettingsViewModel"]
    end

    subgraph DOMAIN["Домен и таймер"]
        CTRL["WorkoutController<br/>runtime-копии упражнений"]
        ENG["TimerEngine<br/>Prepare/Work/Rest/Finished"]
        MODEL["WorkoutProgram + ProgramItem<br/>Exercise + ExerciseMedia"]
        VALID2["ProgramValidator"]
    end

    subgraph STORAGE["Хранение"]
        ROOM[("Room DB v5<br/>programs, program_items, exercises")]
        FILES[("filesDir/media")]
        DS[("DataStore<br/>настройки")]
    end

    subgraph MEDIA["Медиа"]
        OPT["MediaOptimizer"]
        MST["MediaStorage<br/>1024×768 WebP"]
        PKG["ProgramPackageManager<br/>.timerprog ZIP"]
        VIEW["RoundMediaView<br/>FIT_CENTER"]
    end

    subgraph NATIVE["Платформа"]
        SVC["WorkoutService<br/>foreground"]
        VOSK["Vosk<br/>офлайн-распознавание"]
        TTS["TTS"]
        SFX["SFX + вибрация"]
    end

    TIMER --> TVM
    LIB --> LVM
    EDIT --> EVM
    EXL --> XVM
    EXE --> XVM
    SET --> SVM
    ONB --> SVM

    TVM --> CTRL
    LVM --> CTRL
    LVM --> PKG
    EVM --> MODEL
    XVM --> MODEL
    EVM --> OPT
    XVM --> OPT

    CTRL --> ENG
    CTRL --> SVC
    CTRL --> TTS
    CTRL --> SFX
    ENG --> MODEL

    LVM --> ROOM
    EVM --> ROOM
    XVM --> ROOM
    PKG --> ROOM
    PKG --> FILES
    OPT --> MST
    MST --> FILES
    EVM --> MST
    XVM --> MST

    TIMER --> VIEW
    VIEW --> FILES
    VOSK --> CTRL
    SVM --> DS
```

### Экраны и функции

| Экран | Реализовано |
|---|---|
| Таймер | быстрый таймер, программа, пауза, пропуск, +15 с, «Повторить», стоп, голос |
| Таймер, подготовка/отдых | описание следующего упражнения, название и теги, автопрокрутка |
| Таймер, работа | картинки/GIF упражнения, масштабирование без обрезки |
| Программы | список программ, запуск, импорт/экспорт v1/v2, дублирование, удаление |
| Упражнения | справочник, поиск, фильтры по тегам, редактор, медиа |
| Редактор | название, общие тайминги, линейный список упражнений, свои тайминги |
| Настройки | озвучка, сигналы, вибрация, экран, быстрые таймеры, релизы |
| Онбординг | разрешения, микрофон |

### Внутренние форматы Android

- `exercises` — справочник: название, описание, структурированные теги, медиа.
- `program_items` — линейный список программы: `position`, `exerciseId`,
  необязательные `workSec`/`pauseBeforeSec` и флаг `customTiming`.
- `runtimeItems` — копии упражнений, созданные кнопкой «Повторить» на время
  тренировки; в базу не пишутся.
- Миграции Room: `1→2` mediaJson, `2→3` mediaOptimized, `3→4` infoJson,
  `4→5` упражнения и линейные пункты программы.

---

## 6. Модель данных веб-приложения

```mermaid
erDiagram
    User ||--o{ Exercise : "автор"
    User ||--o{ Program : "владелец"
    User ||--o{ Rating : "ставит"
    User ||--o{ Report : "жалуется"
    User ||--o{ EmailToken : "токены"
    Exercise ||--o{ ExerciseMedia : "медиа"
    Exercise ||--o{ ExerciseTag : "теги"
    Tag ||--o{ ExerciseTag : "используется"
    Exercise ||--o{ Rating : "оценки"
    Exercise ||--o{ Report : "жалобы"
    Program ||--o{ ProgramItem : "пункты"
    Exercise ||--o{ ProgramItem : "выбрано"

    User {
        string id PK
        string email
        string passwordHash
        string role
        datetime emailVerified
    }
    Exercise {
        string id PK
        string authorId FK
        string name
        string description
        string visibility
        string status
        float ratingAvg
        int ratingCount
        int reportCount
    }
    ExerciseMedia {
        string id PK
        string exerciseId FK
        string kind
        string storageKey
        string mime
        int size
        int width
        int height
    }
    Tag {
        string id PK
        string slug
        string kind
        string nameRu
        string nameEn
    }
    Rating {
        string userId FK
        string exerciseId FK
        int value
    }
    Report {
        string id PK
        string exerciseId FK
        string reporterId FK
        string status
    }
    Program {
        string id PK
        string authorId FK
        string name
        int prepareSec
        int workSec
        int restSec
    }
    ProgramItem {
        string programId FK
        int position
        string exerciseId FK
        int workSec
        int pauseBeforeSec
        boolean customTiming
    }
```

---

## 7. Информационные потоки

### 7.1 Регистрация и подтверждение email

```mermaid
sequenceDiagram
    autonumber
    actor U as Пользователь
    participant B as Браузер
    participant N as Server Action
    participant P as Prisma
    participant D as PostgreSQL
    participant M as Resend / console

    U->>B: email + пароль
    B->>N: registerAction
    N->>N: Zod, bcrypt
    N->>P: user.create
    P->>D: INSERT
    N->>P: emailToken.create
    N->>M: письмо со ссылкой
    alt Resend не настроен
        M-->>U: ссылка в логе контейнера
    else Resend настроен
        M-->>U: письмо
    end
    U->>B: /verify?token=...
    B->>N: проверка токена
    N->>P: emailVerified = now
    N-->>B: вход разрешён
```

### 7.2 Создание упражнения с картинкой

```mermaid
sequenceDiagram
    autonumber
    actor U as Пользователь
    participant B as Браузер
    participant N as saveExerciseAction
    participant M as Sharp
    participant S as Storage
    participant P as Prisma
    participant D as PostgreSQL

    U->>B: файл / Ctrl+V
    B->>N: FormData (поля + images)
    N->>N: проверка роли, мата, лимитов
    N->>M: resize 1024×768, WebP, без EXIF
    M-->>N: буфер ~200 КБ
    N->>S: putObject(exercises/uuid.webp)
    N->>P: exercise.create + media
    P->>D: INSERT
    N-->>B: redirect /exercises/:id
```

### 7.3 Просмотр, оценки, жалобы

```mermaid
sequenceDiagram
    autonumber
    actor U as Пользователь
    participant B as Браузер
    participant N as Server Action
    participant P as Prisma
    participant D as PostgreSQL
    participant A as Admin

    U->>B: открыть упражнение
    B->>P: exercise + media + tags
    U->>B: 1–5 звёзд
    B->>N: rateExerciseAction
    N->>P: upsert Rating, пересчёт avg
    U->>B: пожаловаться
    B->>N: reportExerciseAction
    N->>P: INSERT Report, reportCount++
    alt reportCount >= 3
        N->>P: status = HIDDEN
    end
    A->>P: /admin: скрыть / вернуть / удалить
```

### 7.4 Конструктор программы и экспорт

```mermaid
sequenceDiagram
    autonumber
    actor U as Пользователь
    participant B as Браузер
    participant N as saveProgramAction
    participant P as Prisma
    participant E as export route
    participant Z as JSZip
    participant S as Storage
    participant A as Android

    U->>B: программа + линейный список упражнений
    B->>N: FormData
    N->>P: Program + ProgramItem
    U->>B: Скачать .timerprog
    B->>E: GET /api/programs/:id/export
    E->>P: программа, упражнения, теги, медиа
    E->>S: чтение файлов, SHA-256
    E->>Z: program.json + media/
    Z-->>B: ZIP (.timerprog)<br/>v1 без своих таймингов, иначе v2
    B-->>A: файл вручную
```

### 7.5 Импорт в приложение и запуск тренировки

```mermaid
sequenceDiagram
    autonumber
    actor U as Пользователь
    participant A as Android
    participant PKG as ProgramPackageManager
    participant DB as Room
    participant FS as filesDir/media
    participant CTRL as WorkoutController
    participant ENG as TimerEngine
    participant UI as TimerScreen

    U->>A: выбрать .timerprog
    A->>PKG: import(uri)
    PKG->>PKG: ZIP, лимиты, SHA-256 (v1/v2)
    PKG->>FS: импорт файлов + нормализация 1024×768
    PKG->>DB: программа, пункты, упражнения
    U->>A: Запустить
    A->>CTRL: startProgram(program)
    CTRL->>ENG: TimerConfig
    ENG-->>UI: фазы, упражнение, остаток
    UI->>UI: Prepare/Rest — описание следующего упражнения
    UI->>UI: Work — медиа упражнения
```

### 7.6 «Повторить» во время тренировки

```mermaid
sequenceDiagram
    autonumber
    actor U as Пользователь
    participant UI as TimerScreen
    participant CTRL as WorkoutController
    participant ENG as TimerEngine

    U->>UI: Повторить / голосовая команда
    UI->>CTRL: addRound()
    CTRL->>CTRL: source = текущее упражнение
    CTRL->>CTRL: runtimeItems[total+1] =<br/>упражнение + тайминги
    CTRL->>ENG: addRound(pause)
    ENG-->>UI: упражнение total+1
    Note over CTRL,UI: копия живёт только до остановки
```

---

## 8. Форматы и лимиты

### `.timerprog`

```text
program.json
media/<uuid>.webp
media/<uuid>.gif
```

`program.json`:

| Поле | Назначение |
|---|---|
| `schemaVersion` | `2` для своих таймингов; `1` — совместимость со старыми приложениями |
| `mediaOptimized` | признак нормализованных картинок |
| `name`, `defaults` / `prepareSec`, `workSec`, `restSec` | параметры программы |
| `exercises` | v2: справочник упражнений с медиа и SHA-256 |
| `items` | v2: линейный список, ссылки на упражнения и свои тайминги |
| `rounds`, `mediaByRound` | v1: старый формат по раундам, читается и конвертируется |

### Медиа

| Параметр | Значение |
|---|---|
| Статичная картинка | 1024×768, 4:3, прозрачные поля, WebP |
| Размер картинки | ~200 КБ (веб), до 350 КБ (Android) |
| GIF | до 1 МБ, не перекодируется |
| Видео | не поддерживается в справочнике; старые программы импортируются без видео |
| Лимит упражнения | 1 МБ |
| Лимит пакета | 10 МБ |

---

## 9. Внешние зависимости и деградация

| Зависимость | Если недоступна |
|---|---|
| Resend | письма печатаются в лог контейнера |
| S3 | файлы пишутся в `MEDIA_DIR` |
| KeenDNS | сайт доступен только по LAN `192.168.1.x:8090` |
| Docker Hub | сборка невозможна; настроено зеркало |
| Vosk-модель | голосовые команды не работают, таймер работает |
| TTS | озвучка не работает, сигналы и вибрация остаются |

---

## 10. Эксплуатация

| Что | Где |
|---|---|
| Репозиторий на сервере | `/srv/timer` |
| Compose | `/srv/timer/web` |
| Production `.env` | `/srv/timer/web/.env` |
| PostgreSQL | `/srv/timer-data/postgres` |
| Медиа | `/srv/timer-data/media` |
| Локальные секреты | `local/access.env`, `local/ACCESS.md` |

Обновление:

```bash
cd /srv/timer
git pull --ff-only
cd web
sudo docker compose up -d --build
```
