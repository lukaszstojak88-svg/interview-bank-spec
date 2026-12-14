# Baza danych

PostgreSQL 16. Schemat zarządzany wyłącznie przez Liquibase, Hibernate w trybie `validate`.

```
src/main/resources/db/changelog/
├── db.changelog-master.yaml     # includeAll: db/changelog/changes/ (kolejność alfabetyczna)
└── changes/
    ├── 001-init-schema.sql
    ├── 002-seed-categories.sql
    ├── 003-question-set.sql
    └── 004-practice.sql
```

Changesety w formacie Liquibase formatted SQL (`--liquibase formatted sql`, `--changeset interview-bank:NNN-id`, opcjonalnie `--rollback`). Poniżej DDL bez nagłówków Liquibase.

## 1. Zasady

Konwencje migracji i nazewnictwa: `.claude/rules/migrations.md`. Najważniejsze: schemat tylko przez Liquibase, `ddl-auto=validate`, nigdy nie edytujemy zatwierdzonego changesetu (pilnuje tego hook `PreToolUse`), zmiany zawsze nowym changesetem.

## 2. Schemat

### 001-init-schema.sql

```sql
create table category (
    id          bigint generated always as identity primary key,
    slug        varchar(40)  not null unique,
    name        varchar(100) not null,
    description varchar(500),
    created_at  timestamptz  not null default now()
);

create table question (
    id                 bigint generated always as identity primary key,
    category_id        bigint       not null references category(id),
    text               varchar(1000) not null,
    difficulty         varchar(10)  not null check (difficulty in ('EASY','MEDIUM','HARD')),
    good_answer_points jsonb        not null default '[]'::jsonb,
    red_flags          jsonb        not null default '[]'::jsonb,
    follow_ups         jsonb        not null default '[]'::jsonb,
    time_minutes       smallint     check (time_minutes between 1 and 60),
    source             varchar(10)  not null check (source in ('AI','MANUAL')),
    content_hash       char(64)     not null,
    active             boolean      not null default true,
    created_at         timestamptz  not null default now(),
    constraint uq_question_category_hash unique (category_id, content_hash)
);
create index ix_question_category_difficulty on question (category_id, difficulty) where active;
```

### 002-seed-categories.sql

Kategorie startowe: `java`, `spring`, `sql` (SQL / PostgreSQL), `jpa` (JPA / Hibernate), `testing` (Testowanie), `architecture` (Architektura). Bez pytań: pytania powstają przez generowanie lub ręcznie. Opcjonalnie dane demo (changeset z `context:demo` lub profil `demo`) z kilkoma pytaniami na kategorię, żeby losowanie działało bez klucza API (do decyzji w kroku 3 planu).

### 003-question-set.sql

```sql
create table question_set (
    id              bigint generated always as identity primary key,
    params          jsonb       not null,
    seed            bigint      not null,
    requested_count int         not null,
    created_at      timestamptz not null default now()
);

create table question_set_item (
    question_set_id bigint not null references question_set(id) on delete cascade,
    question_id     bigint not null references question(id),
    position        int    not null,
    primary key (question_set_id, position),
    constraint uq_set_question unique (question_set_id, question_id)
);
create index ix_set_item_question on question_set_item (question_id);
```

### 004-practice.sql

```sql
create table practice_session (
    id              bigint generated always as identity primary key,
    question_set_id bigint      not null references question_set(id),
    created_at      timestamptz not null default now(),
    finished_at     timestamptz
);

create table practice_answer (
    id          bigint generated always as identity primary key,
    session_id  bigint        not null references practice_session(id) on delete cascade,
    question_id bigint        not null references question(id),
    position    int           not null,
    answer_text varchar(4000) not null,
    score       smallint      not null check (score between 0 and 100),
    evaluation  jsonb         not null,
    created_at  timestamptz   not null default now(),
    constraint uq_answer_session_question unique (session_id, question_id)
);
create index ix_answer_session on practice_answer (session_id);
```

## 3. `content_hash`

`ContentHasher` liczy SHA-256 (hex, 64 znaki) z treści pytania po normalizacji:

1. Unicode NFKC.
2. Małe litery (`Locale.ROOT`).
3. Usunięcie znaków interpunkcyjnych na końcu i zastąpienie ciągów białych znaków pojedynczą spacją, `trim`.

Unikalność w obrębie kategorii (`category_id, content_hash`). Deduplikacja wychwytuje identyczne i prawie identyczne (różnice w wielkości liter, spacjach) pytania; nie wykrywa parafraz. Unikanie parafraz to zadanie promptu (lista istniejących pytań w kontekście, patrz `claude_integration.md`).

## 4. Zapytania wymagające uwagi

- **Liczniki kategorii** (`questionCount`, `byDifficulty`): jedno zapytanie agregujące z `group by category_id, difficulty`, nie N zapytań.
- **Losowanie:** pobranie projekcji `(id, category_id, difficulty)` dla kandydatów, próbkowanie w Javie, potem `findAllById` z zachowaniem kolejności.
- **`excludePreviouslyUsed`:** `not exists (select 1 from question_set_item where question_id = q.id)`.
- **Lista pytań i zestawy:** unikać N+1 (`@EntityGraph` lub fetch join dla kategorii); test sprawdza liczbę zapytań tam, gdzie to istotne (patrz `test.md`).

## 5. Środowiska

| Środowisko | Źródło bazy |
|---|---|
| Testy | Testcontainers, `postgres:16-alpine` (wersja przypięta), `@ServiceConnection` |
| Dev lokalnie | `TestInterviewBankApplication` (Testcontainers w trybie dev) lub `docker compose up db` |
| docker-compose | serwis `db` z wolumenem, aplikacja w osobnym serwisie |

Dane dostępowe w `application.yml` przez zmienne środowiskowe (`DB_URL`, `DB_USER`, `DB_PASSWORD`), bez sekretów w repozytorium.
