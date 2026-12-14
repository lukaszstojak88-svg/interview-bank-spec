# API

Dwie powierzchnie: REST (`/api/**`, JSON) i strony MVC (HTML). Oba korzystają z tych samych serwisów. Dokumentacja REST: Swagger UI (`/swagger-ui.html`), specyfikacja OpenAPI (`/v3/api-docs`).

## 1. Konwencje REST

- Ścieżki w liczbie mnogiej, `kebab-case`, prefiks `/api`.
- JSON w `camelCase`; enumy jako napisy wielkimi literami (`EASY`, `MEDIUM`, `HARD`).
- Walidacja wejścia przez Bean Validation; błędy walidacji zwracają 400 z listą pól.
- Błędy w formacie **RFC 9457 / `ProblemDetail`** (`application/problem+json`): `type`, `title`, `status`, `detail`, plus `errors` przy walidacji.
- Stronicowanie: `page` (od 0), `size` (domyślnie 20, maks. 100); odpowiedź zawiera `content`, `page`, `size`, `totalElements`, `totalPages`.
- Daty w ISO-8601 UTC.
- Bez wersjonowania w ścieżce na tym etapie (demo); zmiany łamiące opisywać w README.

## 2. Kody błędów

| Status | Kiedy |
|---|---|
| 400 | Niepoprawne dane wejściowe (walidacja, zły parametr) |
| 404 | Nie znaleziono kategorii, pytania, zestawu lub sesji |
| 409 | Konflikt, np. kategoria o tym `slug` już istnieje |
| 422 | Żądanie poprawne składniowo, ale nie do wykonania (np. losowanie przy pustym banku) |
| 429 | Przekroczony limit wywołań (rate limit) |
| 502 | Błąd odpowiedzi z Anthropic API lub niepoprawna odpowiedź modelu po wyczerpaniu ponowień |
| 503 | Anthropic API niedostępne lub timeout |

## 3. Kategorie

### `GET /api/categories`
Lista kategorii z liczbą pytań i rozkładem trudności.

```json
[
  {"slug": "spring", "name": "Spring", "description": null,
   "questionCount": 28, "byDifficulty": {"EASY": 6, "MEDIUM": 14, "HARD": 8}}
]
```

### `POST /api/categories`
Treść: `{"slug": "kafka", "name": "Kafka", "description": "..."}`. `slug`: `[a-z0-9-]{2,40}`, unikalny. Odpowiedź: 201 + `Location`.

## 4. Pytania

### `GET /api/questions`
Parametry: `category` (slug), `difficulty`, `q` (fraza w treści), `page`, `size`. Zwraca tylko pytania aktywne.

### `GET /api/questions/{id}`
Pełny obiekt pytania:

```json
{
  "id": 101, "category": "spring", "difficulty": "HARD",
  "text": "Jak zachowa się @Transactional przy wywołaniu metody z tej samej klasy?",
  "goodAnswerPoints": ["proxy AOP", "self-invocation omija proxy", "obejścia", "wpływ na rollback i propagację"],
  "redFlags": ["uważa, że adnotacja zawsze działa"],
  "followUps": ["Jak to przetestujesz?"],
  "timeMinutes": 5, "source": "AI", "createdAt": "2026-11-20T15:00:00Z"
}
```

### `POST /api/questions`
Ręczne dodanie. Pola wymagane: `category`, `text`, `difficulty`, `goodAnswerPoints` (min. 1). `source` ustawiane na `MANUAL`. Duplikat treści w kategorii: 409.

### `DELETE /api/questions/{id}`
Dezaktywacja (`active = false`), nie fizyczne usunięcie. Odpowiedź 204.

## 5. Generowanie pytań (Claude)

### `POST /api/categories/{slug}/questions/generate`

```json
{"count": 10, "difficulty": "MIXED", "seniority": "MID"}
```

| Pole | Reguły |
|---|---|
| `count` | 1–20 |
| `difficulty` | `EASY`, `MEDIUM`, `HARD`, `MIXED` |
| `seniority` | `JUNIOR`, `MID`, `SENIOR` |

Odpowiedź 201:

```json
{"requested": 10, "added": 9, "skippedDuplicates": 1, "questions": [ /* nowe pytania */ ]}
```

Błędy: 404 (kategoria), 502/503 (problem z Claude). Operacja synchroniczna, może trwać kilkanaście sekund.

## 6. Losowanie i zestawy

### `POST /api/question-sets/draw`

```json
{
  "totalCount": 8,
  "categories": ["java", "spring", "sql"],
  "difficultyDistribution": {"EASY": 2, "MEDIUM": 4, "HARD": 2},
  "excludeQuestionIds": [14, 27],
  "excludePreviouslyUsed": true,
  "seed": 42
}
```

| Pole | Reguły |
|---|---|
| `totalCount` | 1–50; wymagane |
| `categories` | opcjonalne; brak lub pusta lista = wszystkie kategorie |
| `difficultyDistribution` | opcjonalne; suma musi równać się `totalCount` |
| `excludeQuestionIds` | opcjonalne |
| `excludePreviouslyUsed` | opcjonalne, domyślnie `false`; pomija pytania z wcześniejszych zestawów |
| `seed` | opcjonalne; ten sam seed i ten sam stan banku dają ten sam zestaw |

Odpowiedź 201: zestaw (patrz niżej) oraz `warnings`, np. gdy bank ma za mało pytań i zestaw jest krótszy:

```json
{"id": 18, "createdAt": "...", "requestedCount": 8, "actualCount": 7,
 "warnings": ["Kategoria 'java' ma tylko 1 pytanie o trudności HARD; zestaw jest krótszy."],
 "items": [{"position": 1, "question": { /* jak w GET /api/questions/{id} */ }}]}
```

Gdy bank nie zawiera żadnego pasującego pytania: 422.

Zasady rozdziału: patrz `project_spec.md`, sekcja 3.3, oraz poniżej („Algorytm losowania").

### `GET /api/question-sets/{id}`
Zestaw jak wyżej (bez `warnings`).

### `POST /api/question-sets/{id}/items/{questionId}/replace`
Podmienia pytanie na inne, wylosowane z tej samej kategorii i trudności, z pominięciem pytań już w zestawie. Odpowiedź: zaktualizowany zestaw. 422, jeśli brak zamiennika.

### `GET /api/question-sets/{id}/export?format=md|json`
Zwraca plik z nagłówkiem `Content-Disposition: attachment; filename="zestaw-{id}.md"` (lub `.json`). Markdown zawiera dla każdego pytania: kategorię, trudność, czas, kryteria, red flagi, pytania pogłębiające.

### Algorytm losowania
1. Wyznacz zbiór kandydatów: pytania aktywne, w wybranych kategoriach, bez wykluczeń.
2. Podziel `totalCount` równo między kategorie; resztę rozdziel losowo (deterministycznie względem `seed`).
3. Jeśli podano rozkład trudności, spełnij go w obrębie całego zestawu (nie w każdej kategorii).
4. Gdy kategoria lub poziom trudności ma za mało pytań, przekaż brakujące miejsca pozostałym kategoriom/poziomom; jeśli nadal brakuje, zwróć krótszy zestaw z `warnings`.
5. Próbkuj przez `new Random(seed)` (bez seedu: losowy seed zapisany w zestawie, aby można było odtworzyć wynik).
6. Kolejność pytań w zestawie: losowa (tasowanie tym samym generatorem).

## 7. Tryb treningowy

### `POST /api/practice/sessions`
Start sesji na istniejącym zestawie lub z parametrami losowania:

```json
{"questionSetId": 18}
```

albo `{"draw": { /* jak w POST /api/question-sets/draw */ }}`. Odpowiedź 201: `{"id": 7, "questionSetId": 18, "totalQuestions": 8, "currentPosition": 1}`.

### `GET /api/practice/sessions/{id}`
Stan sesji: postęp, odpowiedzi dotychczas ocenione (bez kryteriów nieocenionych pytań).

### `POST /api/practice/sessions/{id}/answers`

```json
{"questionId": 101, "answerText": "Adnotacja działa przez proxy ..."}
```

Walidacja: `answerText` niepusty, maks. 4000 znaków; pytanie należy do zestawu sesji i nie było jeszcze ocenione. Odpowiedź 201:

```json
{
  "score": 63,
  "points": [
    {"point": "proxy AOP", "status": "COVERED", "comment": "..."},
    {"point": "obejścia", "status": "PARTIAL", "comment": "..."},
    {"point": "wpływ na rollback i propagację", "status": "MISSING", "comment": null}
  ],
  "redFlagsHit": [],
  "feedback": "Dobra podstawa ...",
  "betterAnswerHint": "..."
}
```

Statusy: `COVERED`, `PARTIAL`, `MISSING`. Wynik liczony przez `ScoringPolicy` (patrz `claude_integration.md`).

### `GET /api/practice/sessions/{id}/summary`
Średni wynik, wyniki per kategoria, lista tematów do powtórki (kategorie/kryteria z najniższymi wynikami).

## 8. Strony MVC

Mapowanie na makiety i szablony: [frontend.md](frontend.md).

| Metoda i ścieżka | Opis |
|---|---|
| `GET /` | Kategorie i formularz generowania |
| `POST /categories/{slug}/generate` | Wykonuje generowanie, wraca na `/` z podsumowaniem (PRG) |
| `GET /questions` | Bank pytań, filtry `category`, `difficulty`, `q`, `page` |
| `GET /draw` | Formularz losowania |
| `POST /draw` | Losuje i przekierowuje na `/sets/{id}` |
| `GET /sets/{id}` | Zestaw (widok do druku przez CSS `@media print`) |
| `POST /sets/{id}/items/{questionId}/replace` | Podmiana pytania, redirect na `/sets/{id}` |
| `GET /sets/{id}/export.md`, `/export.json` | Pobranie pliku |
| `GET /practice` | Formularz startu treningu |
| `POST /practice` | Tworzy sesję, przekierowuje na pierwsze pytanie |
| `GET /practice/{id}/q/{n}` | Pytanie nr `n` |
| `POST /practice/{id}/q/{n}` | Wysyła odpowiedź, przekierowuje na ocenę |
| `GET /practice/{id}/q/{n}/feedback` | Ocena odpowiedzi |
| `GET /practice/{id}/summary` | Podsumowanie sesji |

Wszystkie formularze POST stosują wzorzec Post/Redirect/Get i chronią przed podwójnym wysłaniem. Komunikaty błędów walidacji wyświetlane przy polach.

## 9. Rate limiting

Ograniczenie liczby wywołań, które uruchamiają Claude (REST: `generate`, `answers`; MVC: odpowiadające formularze POST). Implementacja: **Bucket4j**, kubełki w pamięci per adres IP, limity w `application.yml`:

```yaml
app:
  rate-limit:
    claude-calls-per-minute: 20
```

- Filtr (lub interceptor) obejmuje tylko ścieżki wywołujące Claude; pozostałe endpointy bez limitu.
- Przekroczenie w REST: 429, `ProblemDetail` i nagłówek `Retry-After` (sekundy).
- Przekroczenie w MVC: powrót do formularza z komunikatem „Zbyt wiele żądań, spróbuj za X s".
- Adres IP z `request.getRemoteAddr()`; obsługa `X-Forwarded-For` tylko po jawnym włączeniu w konfiguracji (ryzyko podszywania się).
- Mapa kubełków z ograniczeniem rozmiaru i wygasaniem (np. Caffeine), żeby nie rosła bez końca.
