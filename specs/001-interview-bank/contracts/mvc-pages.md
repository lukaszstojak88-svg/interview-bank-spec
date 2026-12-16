# Kontrakt interfejsu: strony MVC (Thymeleaf)

**Podstawa**: `.claude/.project_spec/api.md` §8, `.claude/.project_spec/frontend.md`, makiety w `.claude/.project_spec/mockups/` (01–06, HTML + PNG).
Wygląd i układ: według makiet; tokeny, struktura szablonów, dostępność i zachowanie jak w frontend.md. Zmiany Δ wynikają ze spec.md i zatwierdzeń z 2026-12-14.

| Metoda i ścieżka | Opis | Makieta / szablon |
|---|---|---|
| `GET /` | kategorie, liczniki (tylko aktywne pytania), formularz generowania (z wyborem języka PL/EN Δ) | 01 · `categories/index.html` |
| `GET /categories/new`, `POST /categories` Δ | dodanie kategorii (`slug`, nazwa, opis); link z ekranu 01 | brak makiety · `categories/new.html`, styl jak `questions/new` |
| `GET /categories/{slug}/edit`, `POST /categories/{slug}/edit` Δ | zmiana nazwy i opisu (`slug` tylko do odczytu); link „Edytuj” na karcie kategorii | brak makiety · `categories/edit.html` |
| `POST /categories/{slug}/delete` Δ | usunięcie pustej kategorii (przycisk na ekranie edycji, widoczny tylko, gdy kategoria nie ma żadnych pytań, także wycofanych: liczba wszystkich, nie licznik aktywnych); przy pytaniach komunikat, PRG | `categories/edit.html` |
| `POST /categories/generate` Δ | generowanie, kategoria w polu `category` formularza (bez JS adres akcji nie może zależeć od wybranej kategorii; zatwierdzone 2026-12-15 zamiast `/categories/{slug}/generate`), PRG z podsumowaniem (zamówiono/dodano/duplikaty/odrzucone) | 01 |
| `GET /questions` | bank: filtry `category`, `difficulty`, `q`, `language` Δ, `page`; pytania wycofane widoczne po `includeInactive` Δ | 02 · `questions/list.html` |
| `GET /questions/new`, `POST /questions` | ręczne dodanie (z językiem Δ) | brak makiety · `questions/new.html` |
| `GET /questions/{id}/edit`, `POST /questions/{id}/edit` Δ | edycja; pole języka aktywne tylko dla pytania spoza zapisanych zestawów, inaczej tylko do odczytu z wyjaśnieniem | brak makiety, styl jak `new` |
| `POST /questions/{id}/withdraw`, `POST /questions/{id}/restore` Δ | wycofanie i przywrócenie (POST, PRG) | 02 |
| `GET /draw`, `POST /draw` | formularz i losowanie → `/sets/{id}`; wybór języka zestawu PL/EN (domyślnie język interfejsu), zestaw jednojęzyczny Δ | 03 · `draw/form.html` |
| `GET /sets?page=n` Δ | lista zapisanych zestawów od najnowszego, po 20 na stronę; niepoprawny numer strony = pierwsza strona; pozycja „Zestawy” w nawigacji (FR-023a) | brak makiety · `sets/list.html` |
| `GET /sets/{id}` | zestaw (z językiem treści); wersja do druku przez `@media print`; przycisk „Trenuj na tym zestawie” Δ (formularz `POST /practice` z `questionSetId`, ukryty w druku) | 03 · `sets/detail.html` |
| `POST /sets/{id}/items/{questionId}/replace` | podmiana (ta sama kategoria, trudność i język Δ), PRG | 03 |
| `GET /sets/{id}/export.md`, `/export.json` | pobranie pliku | |
| `GET /practice`, `POST /practice` | start treningu z parametrami losowania; `POST` przyjmuje też `questionSetId` (z przycisku na `/sets/{id}` Δ); tworzy nową sesję i przekierowuje na pierwsze pytanie | brak makiety · `practice/start.html` |
| `GET /practice/{sessionId}/q/{n}` | pytanie nr n; **bez kryteriów i red flag w HTML** | 04 · `practice/question.html` |
| `POST /practice/{sessionId}/q/{n}` | wysłanie odpowiedzi → ocena | 04 |
| `POST /practice/{sessionId}/q/{n}/skip` Δ | pominięcie pytania, wynik 0, bez AI | 04 |
| `GET /practice/{sessionId}/q/{n}/feedback` | ocena odpowiedzi | 05 · `practice/feedback.html` |
| `GET /practice/{sessionId}/summary` | podsumowanie (pominięte oznaczone „pominięte") | 06 · `practice/summary.html` |
| strony błędów 404/500 + „sesja wygasła lub nie istnieje" Δ (jedna strona dla nieznanego i usuniętego UUID) | czytelne komunikaty | `error/*.html` |

`{sessionId}` to **UUID** (FR-024a); kolejny numer pytania `n` to pozycja w zestawie. Adresy sesji nie pojawiają się nigdzie poza przekierowaniami sesji
(brak listy sesji, brak linków w zestawach i banku). Przycisk „Trenuj na tym zestawie” zawsze tworzy nową sesję i nie ujawnia istniejących.

## Język interfejsu (Δ, FR-043, konstytucja 1.1.0)

- Każda strona ma w nagłówku `layout.html` przełącznik „PL | EN”: dwa linki do bieżącego adresu z `?lang=pl` / `?lang=en`, z zachowaniem pozostałych parametrów zapytania. Działa bez JS; aktywny język oznaczony tekstem i `aria-current`, nie tylko kolorem.
- Wybór zapisuje ciasteczko `lang` (365 dni); pierwsza wizyta: polski. Atrybut `<html lang>` odpowiada językowi interfejsu, a elementy z treścią pytania mają `lang` języka pytania.
- Wszystkie teksty interfejsu przez `#{klucz}` z `messages.properties` / `messages_en.properties`; w szablonach nie ma wpisanych tekstów. Makiety (po polsku) wyznaczają układ i treść PL; wersja EN ma ten sam układ.
- Wartości domyślne pól „język” w formularzach generowania, dodania pytania i losowania = bieżący język interfejsu (FR-041).
- Nie tłumaczymy treści pytań, nazw kategorii ani wyników oceny AI.

## Zasady wspólne

- PRG dla wszystkich formularzy POST; komunikaty przez flash attributes; błędy walidacji przy polach, wartości zachowane.
- Przyciski generowania i oceny: blokada po wysłaniu („Generuję…", „Oceniam…"), dodatkowo blokada po stronie serwera (bez JS) → komunikat „operacja w toku".
- Przekroczony limit: powrót do formularza z komunikatem „Zbyt wiele żądań, spróbuj za X s".
- Puste ekrany (bank, losowanie, trening) wyjaśniają, że trzeba dodać lub wygenerować pytania, i wskazują te akcje (FR-042).
- `th:text` dla wszystkich danych; `th:utext` zabronione dla treści użytkownika i modelu.
- Dostępność: etykiety, kontrast ≥ 4.5:1, cele ≥ 44 px, trudność i statusy tekstem (FR-034).
- Strona nie wymaga JavaScriptu (FR-031).
- Strony banku i zestawów są jawne; ochrona kryteriów dotyczy tylko stron `/practice/**` (FR-025, SC-005).
