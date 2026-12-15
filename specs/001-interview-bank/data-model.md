# Model danych: Interview Bank

**Spec**: [spec.md](spec.md) | **Źródło bazowe**: `.claude/.project_spec/database.md` (zmiany zatwierdzone 2026-12-14 oznaczono **Δ**)

PostgreSQL 16, schemat wyłącznie przez Liquibase (SQL), `ddl-auto=validate`. Żaden changeset nie został jeszcze zatwierdzony ani
zastosowany, więc zmiany Δ wchodzą bezpośrednio do planowanych changesetów `001` i `005` (zasada VI: po zatwierdzeniu changesetów edytować już nie wolno).

**Δ Identyfikatory (review PR #3, 2026-12-15)**: każda tabela z kolumną `id` bierze wartości z własnej sekwencji `<tabela>_seq` z krokiem 50 (`allocationSize = 50` w JPA), a nie z kolumny identity. Dla `category` i `question` robi to changeset `003-id-sequences` (001 i 002 są już zatwierdzone); nowe tabele (`004-question-set`, `005-practice`) tworzą sekwencje od razu. Kolumna ma `default nextval(...)`, więc zwykłe inserty SQL też działają.

## Encje i relacje

```
category 1 ──── * question
question_set 1 ──── * question_set_item * ──── 1 question
question_set 1 ──── * practice_session 1 ──── * practice_answer * ──── 1 question
```

## category

| Pole | Typ | Reguły |
|---|---|---|
| id | bigint, PK, **Δ sekwencja** `category_seq` (krok 50) | |
| slug | varchar(40), unique | `[a-z0-9-]{2,40}`; duplikat → 409 (FR-002); **niezmienny** po utworzeniu |
| name | varchar(100) | wymagane; edytowalne (FR-002), jedna wartość niezależna od języka interfejsu |
| description | varchar(500) | opcjonalne |
| created_at | timestamptz | domyślnie `now()` |

Startowe: `java`, `spring`, `sql`, `jpa`, `testing`, `architecture` (changeset `002`, **bez** pytań, FR-042).

**Usuwanie (FR-002)**: dozwolone tylko, gdy kategoria nie ma żadnych pytań (także wycofanych); serwis sprawdza to przed usunięciem → 409. Klucz obcy `question.category_id` (bez `on delete`) blokuje usunięcie także na poziomie bazy. Schemat bez zmian.

## question

| Pole | Typ | Reguły |
|---|---|---|
| id | bigint, PK, **Δ sekwencja** `question_seq` (krok 50) | stabilne przy edycji |
| category_id | bigint FK → category | wymagane |
| **Δ language** | varchar(2) | `PL`/`EN`; domyślne `PL` w bazie, ale aplikacja zawsze zapisuje wartość jawnie: z formularza albo z języka interfejsu (FR-041) |
| text | varchar(1000) | 10–1000 znaków, edytowalna (FR-006) |
| difficulty | varchar(10) | `EASY`/`MEDIUM`/`HARD` |
| good_answer_points | jsonb | tablica napisów, min. 1 (FR-003); w AI 2–6 |
| red_flags | jsonb | tablica, w AI 0–4 |
| follow_ups | jsonb | tablica, w AI 0–3 |
| time_minutes | smallint, **Δ not null** | 1–60, wymagane (FR-003); `database.md` dopuszcza `null`, spec ma pierwszeństwo |
| source | varchar(10) | `AI`/`MANUAL` (FR-003) |
| content_hash | char(64) | SHA-256 znormalizowanej treści (NFKC, małe litery, interpunkcja końcowa, białe znaki) |
| active | boolean | domyślnie `true`; wycofanie → `false`, przywrócenie → `true` |
| created_at | timestamptz | |
| **Δ updated_at** | timestamptz | ustawiane przy edycji |

Ograniczenie: `unique (category_id, content_hash)` (FR-007, SC-003). Edycja przelicza hash; kolizja → 409 (FR-006a).
Edytowalne pola (historyjka 1, scenariusz 7): treść, punkty, red flagi, pytania pogłębiające, trudność, czas oraz **`language` tylko wtedy, gdy pytanie nie występuje w żadnym `question_set_item`** (FR-006a; serwis sprawdza `exists` → inaczej 409). `category_id` jest niezmienne. Dzięki temu zestaw pozostaje jednojęzyczny także po edycjach. Hash nie zależy od języka, więc zmiana języka nie przelicza kolizji.

Liczniki kategorii (`questionCount`, `byDifficulty`, FR-004) obejmują tylko pytania z `active = true`.
Indeks: `(category_id, difficulty) where active`; **Δ** `(language)` nie jest potrzebny przy małej skali.

**Przejścia stanu**: `active` ⇄ `inactive` (wycofanie/przywrócenie). Wycofane pytanie nie jest losowane ani oferowane jako zamiennik, ale pozostaje w istniejących zestawach i sesjach.

## question_set / question_set_item

`question_set(id, params jsonb, seed bigint, requested_count int, created_at)`: `params` to parametry losowania (kategorie, rozkład
trudności, wykluczenia, flaga `excludePreviouslyUsed`, **Δ język**, zawsze ustalony: podany albo język interfejsu), `seed` zawsze zapisany (FR-018/019).
Wszystkie pytania zestawu mają ten sam `language` co `params.language` (FR-014); losowanie i podmiana (FR-020) biorą pod uwagę tylko pytania w tym języku.
`question_set_item(question_set_id FK cascade, question_id FK, position int)`: PK `(question_set_id, position)`, unikalne `(question_set_id, question_id)` (brak powtórzeń).
Skład zestawu (które `question_id`) nie zmienia się po edycji pytania; widok i eksport pokazują aktualną treść (FR-006a).
Podmiana pytania zmienia wiersz o danym `position`.

Zapytanie `excludePreviouslyUsed`: `not exists (select 1 from question_set_item where question_id = q.id)`.

## practice_session

| Pole | Typ | Reguły |
|---|---|---|
| id | bigint, PK, **Δ sekwencja** `practice_session_seq` (krok 50) | wewnętrzne, nie wystawiane w URL |
| **Δ public_id** | uuid, unique, not null | losowy UUID v4; jedyny identyfikator w API i adresach (FR-024a) |
| question_set_id | bigint FK | |
| created_at | timestamptz, not null | |
| **Δ last_activity_at** | timestamptz, not null | przy utworzeniu równe `created_at`; aktualizowane przy każdej odpowiedzi/pominięciu; podstawa retencji (FR-024b) |
| finished_at | timestamptz | ustawiane po ostatnim pytaniu |

Indeks: `(last_activity_at)` dla zadania czyszczącego. Retencja: sesje z `last_activity_at < now() − retention-days (90)` są usuwane razem z odpowiedziami (`on delete cascade`).
Nieznany `public_id` i sesja usunięta przez retencję są nierozróżnialne: oba przypadki dają tę samą stronę „sesja wygasła lub nie istnieje” (REST: 404); system nie przechowuje śladów usuniętych sesji.

## practice_answer

| Pole | Typ | Reguły |
|---|---|---|
| id | bigint, PK, **Δ sekwencja** `practice_answer_seq` (krok 50) | |
| session_id | bigint FK cascade | |
| question_id | bigint FK | `unique (session_id, question_id)`, jedna odpowiedź na pytanie (FR-026) |
| position | int | pozycja w zestawie |
| **Δ status** | varchar(10) | `ANSWERED`/`SKIPPED` |
| answer_text | varchar(4000) | **Δ nullable**: wymagane i niepuste dla `ANSWERED`, `null` dla `SKIPPED` (check) |
| score | smallint | 0–100; `SKIPPED` → 0 |
| evaluation | jsonb | snapshot oceny: kryteria (tekst + status + komentarz), trafione red flagi, feedback, wskazówka; dla `SKIPPED` `{}` |
| created_at | timestamptz | |

Check: `(status = 'ANSWERED' and answer_text is not null) or (status = 'SKIPPED' and answer_text is null)`.

## Reguły walidacji (ze specyfikacji)

- Odpowiedź: niepusta po `trim`, maks. 4000 znaków (FR-026).
- Pytanie w odpowiedzi musi należeć do zestawu sesji i nie być jeszcze ocenione/pominięte (409 przy powtórce).
- Liczba pytań: generowanie 1–20, losowanie 1–50; suma rozkładu trudności = `totalCount` (FR-008, FR-014, FR-015).
- `slug`: `[a-z0-9-]{2,40}`.

## Wartości liczone w kodzie

`score = clamp(round(100 × Σ wagi / liczba kryteriów − 15 × liczba trafionych red flag), 0, 100)`. Średnia sesji i wyniki per kategoria uwzględniają `SKIPPED` jako 0 (FR-030). „Tematy do powtórki": kryteria o statusie `MISSING`/`PARTIAL` z snapshotów oraz pominięte pytania.
