# Frontend (Thymeleaf)

Interfejs renderowany po stronie serwera: Thymeleaf i jeden arkusz CSS. Bez frameworka JS i bez kroku budowania frontu. JavaScript tylko tam, gdzie poprawia użyteczność i działa jako dodatek (np. blokada przycisku po wysłaniu formularza); wszystko musi działać także bez niego.

## 1. Makiety

Makiety są w katalogu [mockups/](mockups/). Każdy ekran ma wersję HTML (otwierana w przeglądarce, linki między ekranami działają) i PNG. Makiety są **wzorcem wyglądu i układu**; dane w nich są przykładowe. Interaktywna wersja makiet (plansza projektowa): https://claude.ai/artifact/FDoZQzyg5YnKMvMSNGdnyB

| # | Ekran | Makieta | Ścieżka | Szablon |
|---|---|---|---|---|
| 1 | Kategorie i generowanie | [HTML](mockups/01-kategorie.html) · [PNG](mockups/01-kategorie.png) | `GET /` | `templates/categories/index.html` |
| 2 | Bank pytań | [HTML](mockups/02-bank-pytan.html) · [PNG](mockups/02-bank-pytan.png) | `GET /questions` | `templates/questions/list.html` |
| 3 | Losowanie i zestaw | [HTML](mockups/03-losowanie.html) · [PNG](mockups/03-losowanie.png) | `GET /draw`, `GET /sets/{id}` | `templates/draw/form.html`, `templates/sets/detail.html` |
| 4 | Trening: pytanie | [HTML](mockups/04-trening-pytanie.html) · [PNG](mockups/04-trening-pytanie.png) | `GET /practice/{id}/q/{n}` | `templates/practice/question.html` |
| 5 | Trening: ocena | [HTML](mockups/05-trening-ocena.html) · [PNG](mockups/05-trening-ocena.png) | `GET /practice/{id}/q/{n}/feedback` | `templates/practice/feedback.html` |
| 6 | Trening: podsumowanie | [HTML](mockups/06-trening-podsumowanie.html) · [PNG](mockups/06-trening-podsumowanie.png) | `GET /practice/{id}/summary` | `templates/practice/summary.html` |

Ekrany bez makiety (zbudować w tym samym stylu, minimalistycznie):
- `GET /practice`: formularz startu treningu (wybór istniejącego zestawu albo parametry losowania jak na ekranie 3).
- Formularz ręcznego dodania pytania (`GET /questions/new`).
- Strony błędów 404 i 500 (`templates/error/*.html`).

Na makiecie 3 zestaw jest pokazany obok formularza. W implementacji `POST /draw` przekierowuje na `/sets/{id}`, który może mieć ten sam układ (formularz po lewej, zestaw po prawej) albo sam zestaw. Wybór do potwierdzenia przy kroku implementacji widoków.

## 2. Struktura szablonów

```
templates/
├── layout.html              # wspólny layout: <head>, nagłówek, nawigacja, slot treści
├── fragments/
│   ├── badges.html          # kategoria, trudność, status kryterium
│   ├── question-card.html   # karta pytania (zwinięta/rozwinięta)
│   ├── pagination.html
│   ├── form-errors.html
│   └── flash.html           # komunikaty po PRG (sukces, ostrzeżenia, błąd)
├── categories/index.html
├── questions/list.html, questions/new.html
├── draw/form.html
├── sets/detail.html
├── practice/start.html, question.html, feedback.html, summary.html
└── error/404.html, error/500.html
static/css/app.css
```

Layout przez Thymeleaf Layout Dialect albo fragmenty (`th:replace`); wybór do potwierdzenia w kroku implementacji (domyślnie: fragmenty, bez dodatkowej zależności).

## 3. Styl wizualny (tokeny z makiet)

Zdefiniować jako zmienne CSS w `app.css`:

| Token | Wartość | Użycie |
|---|---|---|
| `--bg` | `#F5F7FA` | tło strony |
| `--surface` | `#FFFFFF` | karty, nagłówek |
| `--border` | `#E2E8F0` | obramowania kart, separatory |
| `--border-input` | `#CBD5E1` | pola formularzy |
| `--text` | `#0F172A` | tekst główny |
| `--text-2` | `#334155` | etykiety, przyciski drugorzędne |
| `--text-muted` | `#475569` | opisy, metadane |
| `--primary` | `#2F5BEA` | przyciski główne, linki, aktywne elementy |
| `--primary-dark` | `#1E3A8A` | tekst na jasnym tle akcentu, poziom HARD |
| `--primary-soft` | `#EAF0FF` | aktywna nawigacja, chipy, komunikaty |
| `--diff-easy` | `#BFD0FA` | trudność EASY (tekst `--text`) |
| `--diff-medium` | `#6D8FF0` | trudność MEDIUM (tekst `--text`) |
| `--diff-hard` | `#1E3A8A` | trudność HARD (tekst biały) |

- Czcionka: Inter (Google Fonts) z fallbackiem `system-ui, sans-serif`. Rozważyć lokalne hostowanie czcionki zamiast CDN.
- Promienie: karty 14 px, przyciski i pola 8–10 px, chipy pełne zaokrąglenie.
- Odstępy: siatka 4/8 px; główny kontener `max-width: 1200px`, padding 32/40 px.
- Nagłówek: logo, nawigacja (Kategorie, Pytania, Losowanie, Trening) z wyróżnieniem aktywnej pozycji.

## 4. Zachowanie

- **PRG** dla wszystkich formularzy POST; komunikaty po przekierowaniu przez flash attributes.
- **Długie operacje** (generowanie, ocena): po wysłaniu przycisk zablokowany i z tekstem „Generuję…" / „Oceniam…" (mały skrypt `onsubmit`), bez tego formularz nadal działa.
- **Walidacja:** błędy przy polach (`th:errors`), wartości formularza zachowane po błędzie.
- **Kryteria w treningu** nie są renderowane w HTML przed wysłaniem odpowiedzi (nie tylko ukryte CSS).
- **Eksport:** linki `.md`/`.json` z `Content-Disposition: attachment`; „Drukuj" otwiera ten sam widok, a `@media print` ukrywa nawigację, przyciski i formularze, ustawia czarny tekst na białym tle i zapobiega dzieleniu pytań między strony (`break-inside: avoid`).
- **Podmiana pytania** w zestawie: formularz POST (nie link GET), bo zmienia stan.

## 5. Dostępność i bezpieczeństwo

- Semantyczny HTML: `<header>`, `<nav>`, `<main>`, nagłówki w kolejności, listy dla list.
- Każde pole z `<label for>`; grupy (checkboxy kategorii, rozkład trudności) w `<fieldset>` z `<legend>`.
- Kontrast tekstu min. 4.5:1; poziomy trudności i statusy kryteriów rozróżnione tekstem/symbolem, nie samym kolorem.
- Cele klikalne min. 44 × 44 px; widoczny focus (`:focus-visible`).
- Responsywność: kolumny zawijają się na wąskim ekranie (flex-wrap), tabele w kontenerze z przewijaniem.
- Wyłącznie `th:text` dla danych (escapowanie); `th:utext` zabronione dla treści od użytkownika lub z modelu.
- Ochrona CSRF dla formularzy POST, jeśli zostanie dodany Spring Security; bez niego zapisać to jako znane ograniczenie w README.
