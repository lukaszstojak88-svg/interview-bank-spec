# Interview Bank: specyfikacja projektu

Aplikacja demo: bank pytań rekrutacyjnych generowanych przez Claude, losowanie zestawów oraz tryb treningowy z oceną odpowiedzi kandydata.

## Dokumenty szczegółowe

| Dokument | Zawartość |
|---|---|
| [api.md](api.md) | Endpointy REST, strony MVC, formaty błędów |
| [database.md](database.md) | Schemat PostgreSQL, changesety Liquibase, indeksy |
| [claude_integration.md](claude_integration.md) | Integracja z Claude: prompty, structured output, odporność na prompt injection |
| [frontend.md](frontend.md) | Widoki Thymeleaf, tokeny wizualne, **odniesienia do makiet** |
| [test.md](test.md) | Strategia testów, Testcontainers, konwencje |
| [implementation_plan.md](implementation_plan.md) | Lista kroków implementacji; szczegóły każdego kroku w [plan/](plan/), stan w [plan/progress.md](plan/progress.md) |
| [mockups/](mockups/) | Makiety GUI (HTML i PNG) |

Zasady pracy: `../CLAUDE.md`. Reguły pisania kodu per typ pliku: `../.claude/rules/`.

## 1. Cel i zakres

### Cel
Pokazać w jednym projekcie typowe wzorce użycia Claude w backendzie Spring Boot: generowanie ustrukturyzowanych danych, tool-free structured output, walidację odpowiedzi modelu, ocenę treści użytkownika i odporność na prompt injection. Projekt jest demonstracyjny, ale pisany jak produkcyjny (warstwy, testy, migracje).

### Funkcje (w zakresie)
1. **Kategorie**: lista, dodawanie (np. `java`, `spring`, `sql`).
2. **Bank pytań**: pytania przypisane do kategorii, z trudnością, kryteriami dobrej odpowiedzi, red flagami i pytaniami pogłębiającymi. Przeglądanie z filtrami, ręczne dodawanie, dezaktywacja.
3. **Generowanie pytań przez Claude** per kategoria, z deduplikacją.
4. **Losowanie zestawu** z wybranych lub wszystkich kategorii, z rozkładem trudności, wykluczeniami i opcjonalnym `seed`. Zapis zestawu, podmiana pytania, eksport do Markdown i JSON, widok do druku.
5. **Tryb treningowy**: kandydat odpowiada na pytania z zestawu, Claude ocenia pokrycie kryteriów, aplikacja liczy wynik i pokazuje podsumowanie sesji.
6. **GUI** w Thymeleaf (bez frameworka JS) oraz REST API z dokumentacją Swagger UI.

### Poza zakresem
- Uwierzytelnianie i konta użytkowników (jedna instancja, bez logowania).
- Parsowanie CV, ocena kandydatów jako ludzi, jakiekolwiek decyzje rekrutacyjne.
- Osobny frontend SPA, aplikacja mobilna, wielojęzyczność interfejsu (UI po polsku).
- Streaming odpowiedzi (możliwe rozszerzenie, patrz `implementation_plan.md`, sekcja „Rozszerzenia”).
- Uruchamianie CI na prawdziwym Anthropic API (testy `live` tylko lokalnie, ręcznie).

## 2. Stack technologiczny

| Obszar | Wybór | Uwagi |
|---|---|---|
| Język | Java 21 (LTS) | |
| Framework | Spring Boot (najnowsza stabilna) | Plan zakłada `@ServiceConnection` (Boot 3.1+); sprawdzić zmiany przy wersji 4.x |
| Rate limiting | Bucket4j | Limity w `application.yml` |
| CI | GitHub Actions | `.github/workflows/ci.yml` |
| Build | Maven | `mvn verify` jako jedna komenda jakości |
| Baza | PostgreSQL 16 | Obraz kontenera przypięty do konkretnej wersji |
| Migracje | Liquibase (changesety w formacie SQL) | `spring.jpa.hibernate.ddl-auto=validate` |
| Dostęp do danych | Spring Data JPA, Hibernate | Natywne zapytania tylko tam, gdzie to uzasadnione |
| Widoki | Thymeleaf | Bez JS frameworków |
| API docs | springdoc-openapi | Swagger UI pod `/swagger-ui.html` |
| Claude | `com.anthropic:anthropic-java` | Wersję i API zweryfikować w dokumentacji (na dzień pisania planu: 2.49.x) |
| Testy | JUnit 5, AssertJ, Mockito, MockMvc, Testcontainers, WireMock | Patrz `test.md` |
| Kontenery | Docker, docker-compose | Postgres + aplikacja |

## 3. Architektura

### 3.1 Widok ogólny

```
Przeglądarka ──HTTP──► Warstwa web ──► Warstwa aplikacji ──► Warstwa domeny / dane ──► PostgreSQL
   (Thymeleaf,          (@Controller,      (serwisy,            (encje JPA,
    Swagger UI)          @RestController)   logika)              repozytoria)
                                               │
                                               ▼
                                        ClaudeGateway (port)
                                               │
                                               ▼
                                   ClaudeGatewayImpl ──► Anthropic API
```

- **Layered, package-by-feature.** Każda funkcja ma własny pakiet; wewnątrz niego rozdzielone: web, serwis, repozytorium, DTO.
- **Jedyny kontakt z SDK Anthropic to pakiet `claude/`.** Reszta kodu zależy od interfejsu `ClaudeGateway`, co umożliwia stuby w testach i wymianę implementacji.
- **Logika biznesowa w serwisach**, nie w kontrolerach i nie w encjach JPA. Kontrolery mapują HTTP na wywołania serwisów.
- **Kontrolery REST i MVC współdzielą serwisy.** Nie wołają się nawzajem.
- **DTO jako Java `record`.** Encje JPA nie wychodzą poza warstwę serwisów.
- Wynik oceny w trybie treningowym liczy kod (`ScoringPolicy`), nie model.

### 3.2 Struktura pakietów

Pakiet bazowy: `com.example.interviewbank`.

```
com.example.interviewbank/
├── InterviewBankApplication.java
├── config/              # ClaudeProperties, ClaudeConfig, JacksonConfig, WebConfig
├── claude/              # ClaudeGateway, ClaudeGatewayImpl, PromptTemplates, ClaudeException
├── category/            # Category, CategoryRepository, CategoryService, CategoryController (REST)
├── question/            # Question, QuestionRepository, QuestionService, QuestionController,
│                        # QuestionGenerationService, ContentHasher, dto/
├── draw/                # DrawService, DrawRequest, DrawResult, DrawStrategy
├── questionset/         # QuestionSet, QuestionSetItem, QuestionSetService, exporter/ (Markdown, JSON)
├── practice/            # PracticeSession, PracticeAnswer, PracticeService,
│                        # AnswerEvaluationService, ScoringPolicy, dto/
├── web/                 # kontrolery MVC: PageController, SetPageController, PracticePageController
├── common/              # ApiExceptionHandler, ProblemDetail helpers, błędy domenowe
src/main/resources/
├── application.yml
├── db/changelog/        # db.changelog-master.yaml, changes/NNN-*.sql
├── prompts/             # generate-questions.txt, evaluate-answer.txt
├── templates/           # layout, fragments, strony
└── static/css/app.css
src/test/java/...        # patrz test.md
```

### 3.3 Główne przepływy

**Generowanie pytań:** formularz/REST → `QuestionGenerationService` → pobranie istniejących pytań kategorii (do unikania powtórzeń) → `ClaudeGateway.completeJson(...)` → walidacja odpowiedzi → obliczenie `content_hash` → zapis z pominięciem duplikatów → podsumowanie (`requested`, `added`, `skippedDuplicates`).

**Losowanie:** żądanie → `DrawService` → pobranie identyfikatorów pasujących do filtrów (kategorie, trudność, wykluczenia) → podział liczby pytań na kategorie i poziomy trudności → próbkowanie z `Random(seed)` → załadowanie encji → zapis `question_set` i `question_set_item` → zwrot zestawu (z ostrzeżeniami, gdy bank ma za mało pytań).

**Trening:** start sesji na bazie zestawu → pytanie po pytaniu: odpowiedź → `AnswerEvaluationService` → `ClaudeGateway` zwraca statusy kryteriów i trafione red flagi → `ScoringPolicy` liczy wynik 0–100 → zapis `practice_answer` → feedback → podsumowanie sesji.

### 3.4 Decyzje architektoniczne

| # | Decyzja | Uzasadnienie |
|---|---|---|
| ADR-1 | Wynik punktowy liczy kod, model zwraca tylko statusy kryteriów | Powtarzalność, testowalność, odporność na manipulację odpowiedzią |
| ADR-2 | Losowanie w Javie na liście identyfikatorów z `Random(seed)` | Determinizm w testach; bank rzędu tysięcy pytań jest tani w pamięci |
| ADR-3 | Deduplikacja przez `content_hash` (SHA-256 z znormalizowanej treści) i unikalny indeks | Gwarancja na poziomie bazy, nie tylko aplikacji |
| ADR-4 | Pola listowe pytania (kryteria, red flagi, follow-upy) jako `jsonb` | Są zawsze czytane razem z pytaniem, nie są przeszukiwane relacyjnie |
| ADR-5 | Schemat wyłącznie przez Liquibase, `ddl-auto=validate` | Powtarzalność i przegląd zmian schematu |
| ADR-6 | Brak uwierzytelniania | Demo na jedną instancję; zaznaczyć w README jako ograniczenie |
| ADR-7 | Synchroniczne wywołania Claude w żądaniu HTTP z jawnymi timeoutami | Prostota; generowanie może trwać kilkanaście sekund, UI to komunikuje |

## 4. Wymagania niefunkcjonalne

- **Bezpieczeństwo:** klucz API tylko ze zmiennej `ANTHROPIC_API_KEY`; nigdy w repozytorium, logach ani odpowiedziach. Treść od użytkownika (odpowiedzi kandydata, opisy) traktowana jako niezaufana (patrz `claude_integration.md`). Walidacja wszystkich wejść. Escapowanie w Thymeleaf (`th:text`, nie `th:utext`).
- **Niezawodność:** timeouty i ograniczona liczba ponowień wywołań Claude; błędy upstream mapowane na kontrolowane odpowiedzi (502/503), bez stack trace dla klienta.
- **Koszty:** limity liczby pytań w jednym generowaniu (maks. 20) i długości odpowiedzi kandydata (maks. 4000 znaków); proste ograniczenie liczby wywołań na minutę.
- **Obserwowalność:** logi strukturalne bez danych wrażliwych; logowanie zużycia tokenów i czasu wywołań; `/actuator/health`.
- **Utrzymywalność:** pokrycie testami opisane w `test.md`; jedna komenda `mvn verify` uruchamia wszystkie testy (poza oznaczonymi `live`).
- **Dostępność (a11y):** semantyczny HTML, etykiety pól, kontrast zgodny z WCAG AA, cele dotykowe min. 44 px.

## 5. Model domeny (skrót)

Szczegóły i DDL: [database.md](database.md).

- **Category**: `slug`, `name`, `description`.
- **Question**: kategoria, treść, trudność (`EASY|MEDIUM|HARD`), kryteria dobrej odpowiedzi, red flagi, pytania pogłębiające, sugerowany czas, źródło (`AI|MANUAL`), `content_hash`, `active`.
- **QuestionSet** i **QuestionSetItem**: zapisany wylosowany zestaw z parametrami losowania i kolejnością pytań.
- **PracticeSession** i **PracticeAnswer**: sesja treningowa, odpowiedź kandydata, wynik, ocena w `jsonb`.

## 6. Słownik

| Termin | Znaczenie |
|---|---|
| Bank pytań | Wszystkie pytania w bazie |
| Zestaw | Wylosowana, zapisana lista pytań |
| Kryterium | Punkt, który powinna zawierać dobra odpowiedź (`good_answer_points`) |
| Red flag | Cecha odpowiedzi sygnalizująca poważny błąd lub niezrozumienie |
| Sesja treningowa | Sekwencja pytań z zestawu, na które odpowiada kandydat |

## 7. Decyzje

### Podjęte
| Obszar | Decyzja |
|---|---|
| Java | 21 (LTS) |
| Spring Boot | najnowsza stabilna wersja w dniu startu implementacji; numer zapisać w `pom.xml` i README |
| Pakiet / groupId | `com.example.interviewbank` / `com.example`, artifactId `interview-bank` |
| Język | kod, identyfikatory, komentarze, commity i logi po angielsku; UI oraz treść pytań i feedbacku po polsku |
| Rate limiting | Bucket4j (w pamięci, per IP) |
| CI | GitHub Actions: `mvn verify` z Testcontainers przy każdym push i PR |
| Widok podsumowania sesji | w zakresie; makieta `mockups/06-trening-podsumowanie` |

### Otwarte (potwierdzić przed danym krokiem)
1. Identyfikator modelu Claude w domyślnej konfiguracji (konfigurowalny w `application.yml`; sprawdzić aktualną listę modeli w dokumentacji Anthropic).
2. Czy treść pytań ma mieć wybór języka (PL/EN). Domyślnie tylko PL.
3. Domyślne limity Bucket4j (proponowane: 20 wywołań Claude na minutę na IP).
