# Kontrakt REST: `/api/**`

**Podstawa**: `.claude/.project_spec/api.md` (konwencje, kody błędów, paginacja, `ProblemDetail`, algorytm losowania obowiązują bez zmian).
Ten plik zawiera **pełną listę endpointów** i **zmiany zatwierdzone 2026-12-14 (Δ)** względem api.md. Dokumentacja wykonywalna: Swagger UI `/swagger-ui.html`, OpenAPI `/v3/api-docs` (springdoc, generowane z kodu).

## Konwencje (skrót)

JSON `camelCase`; enumy WIELKIMI literami; błędy `application/problem+json` (RFC 9457) z `errors` przy walidacji;
stronicowanie `page` (od 0), `size` (domyślnie 20, maks. 100) → `content/page/size/totalElements/totalPages`; daty ISO-8601 UTC.
Kody: 400 walidacja, 404 brak zasobu (sesja wygasła i nieistniejąca dają identyczną odpowiedź 404), 409 konflikt/duplikat/zajęte, 422 niewykonalne, 429 limit, 502 błąd AI, 503 AI niedostępne.

## Endpointy

| Metoda i ścieżka | Opis | Zmiana |
|---|---|---|
| `GET /api/categories` | lista z `questionCount`, `byDifficulty` (tylko pytania aktywne, FR-004) | Δ |
| `POST /api/categories` | tworzy kategorię; 201 + `Location`; 409 duplikat `slug` | |
| `PUT /api/categories/{slug}` | treść `{"name", "description"}`; `slug` niezmienny (nie należy do treści żądania); 200 z kategorią; 404 brak | Δ nowy |
| `DELETE /api/categories/{slug}` | usunięcie pustej kategorii, 204; 409, gdy ma jakiekolwiek pytania (także wycofane); 404 brak | Δ nowy |
| `GET /api/questions` | aktywne pytania; filtry `category`, `difficulty`, `q`, **`language`**, **`includeInactive`**, `page`, `size` | Δ |
| `GET /api/questions/{id}` | pełne pytanie; zawiera **`language`**, **`active`**, `source` | Δ |
| `POST /api/questions` | ręczne dodanie; wymagane `category`, `text`, `difficulty`, `goodAnswerPoints` (≥1), **`timeMinutes` (1–60, FR-003)**; **`language`** (domyślnie język żądania, patrz niżej); duplikat → 409 | Δ |
| `PUT /api/questions/{id}` | edycja treści, punktów, red flag, pytań pogłębiających, trudności i czasu (ta sama walidacja co dodanie, `timeMinutes` wymagane); `category` niezmienne; opcjonalne `language` zmienia język tylko pytania spoza zapisanych zestawów; 409 tylko wtedy, gdy pytanie jest w zestawie, a `language` różni się od obecnego (ten sam język nie jest zmianą) (FR-006a); duplikat → 409; zmiana widoczna w zestawach | Δ nowy |
| `DELETE /api/questions/{id}` | wycofanie (`active=false`), 204 | |
| `POST /api/questions/{id}/restore` | przywrócenie (`active=true`), 204; 404 brak (konflikt niemożliwy: `unique (category_id, content_hash)` obejmuje też wycofane) | Δ nowy |
| `POST /api/categories/{slug}/questions/generate` | generowanie AI (patrz niżej) | Δ |
| `POST /api/question-sets/draw` | losowanie (patrz niżej) | Δ |
| `GET /api/question-sets/{id}` | zestaw z aktualną treścią pytań | |
| `POST /api/question-sets/{id}/items/{questionId}/replace` | podmiana na pytanie z tej samej kategorii, trudności i **języka**; 422 bez zamiennika | Δ |
| `GET /api/question-sets/{id}/export?format=md\|json` | plik z `Content-Disposition: attachment` | |
| `POST /api/practice/sessions` | start sesji (`questionSetId` albo `draw`); 201 `{id, ...}` gdzie `id` to **UUID** | Δ |
| `GET /api/practice/sessions/{id}` | stan sesji (bez kryteriów nieocenionych pytań); `{id}` = UUID | Δ |
| `POST /api/practice/sessions/{id}/answers` | odpowiedź (≤4000 zn.), ocena AI, wynik z `ScoringPolicy` | Δ UUID |
| `POST /api/practice/sessions/{id}/skip` | pominięcie pytania, wynik 0, bez AI | Δ nowy |
| `GET /api/practice/sessions/{id}/summary` | średnia (z pominiętymi jako 0), wyniki per kategoria, tematy do powtórki | Δ |

### Δ Generowanie: `POST /api/categories/{slug}/questions/generate`

Żądanie: `{"count": 1-20, "difficulty": "EASY|MEDIUM|HARD|MIXED", "seniority": "JUNIOR|MID|SENIOR", "language": "PL|EN"}`
(`language` opcjonalne, domyślnie język żądania). Odpowiedź 201:

```json
{"requested": 10, "added": 8, "skippedDuplicates": 1, "rejected": 1, "questions": [ /* nowe pytania, source=AI, active=true */ ]}
```

Błędy: 404 (kategoria), 409 (generowanie dla tej kategorii już trwa z tego adresu), 429, 502, 503.

### Δ Losowanie: `POST /api/question-sets/draw`

Dodane opcjonalne pole `language` (`PL`/`EN`; brak = język żądania). Zestaw jest **zawsze jednojęzyczny**: filtr języka obowiązuje także przy uzupełnianiu braków z innych kategorii i trudności, a język trafia do `params` zestawu. Reszta jak w api.md (`totalCount` 1–50, `categories`, `difficultyDistribution`,
`excludeQuestionIds`, `excludePreviouslyUsed`, `seed`). Odpowiedź 201: zestaw + `warnings`; 422 przy braku jakiegokolwiek pasującego pytania. Bez AI.

### Δ Odpowiedź i pominięcie

`POST .../answers`: `{"questionId": 101, "answerText": "..."}` → 201 z `score`, `points[]`, `redFlagsHit[]`, `feedback`, `betterAnswerHint`.
Błędy: 400 (pusta/za długa odpowiedź, pytanie spoza zestawu), 404 (brak/wygasła sesja), 409 (pytanie już ocenione/pominięte lub ocena w toku), 429, 502, 503.
`POST .../skip`: `{"questionId": 101}` → 201 `{"questionId":101,"status":"SKIPPED","score":0}`; 409 jeśli pytanie już ocenione/pominięte.

## Język żądania (Δ, FR-041, FR-043)

Język żądania ustala ciasteczko `lang` (`pl`/`en`), to samo co w interfejsie; bez ciasteczka obowiązuje `pl` (nagłówek `Accept-Language` jest ignorowany).
Służy jako domyślny `language` przy dodaniu, generowaniu i losowaniu oraz jako język pól `title` i `detail` w `ProblemDetail`, komunikatów walidacji
i nagłówków eksportu Markdown. Klucze JSON, enumy i eksport JSON nie zależą od języka.

## Limity (Δ)

Dwa kubełki na adres IP: **generowanie 3/min**, **ocena odpowiedzi 10/min** (`app.rate-limit.generate-per-minute`, `evaluate-per-minute`).
Przekroczenie → 429, `ProblemDetail`, nagłówek `Retry-After` (sekundy). Pozostałe endpointy (w tym `skip`) bez limitu.

## Zgodność ze specyfikacją

Każda funkcja z historyjek 1–5 ma odpowiednik REST (FR-035). Przed wysłaniem odpowiedzi API sesji (`/api/practice/**`) nie zwraca kryteriów ani red flag nieocenionych pytań (FR-025, SC-005). Endpointy banku i zestawów są jawne zgodnie ze specem (Założenia).
