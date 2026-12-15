# Implementation Plan: Interview Bank

**Branch**: `001-interview-bank` | **Date**: 2026-12-14 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `/specs/001-interview-bank/spec.md`

## Summary

Aplikacja webowa z bankiem pytań rekrutacyjnych IT: kategorie i pytania (ręczne, generowane przez Claude), deterministyczne losowanie zestawów
z seedem (zestawy jednojęzyczne PL/EN), eksport (Markdown/JSON) i druk oraz tryb treningowy z oceną punktową kryteriów przez AI i wynikiem liczonym w kodzie.
Interfejs po polsku i angielsku z przełącznikiem bez JS (konstytucja 1.1.0).
Podejście: monolit Spring Boot z interfejsem renderowanym po stronie serwera (Thymeleaf, bez JS-frameworka) i równoległym REST API (springdoc);
PostgreSQL + Liquibase; jeden moduł (`claude`) izoluje SDK Anthropic za interfejsem `ClaudeGateway`. Szczegóły: [research.md](research.md).

## Technical Context

**Language/Version**: Java 21

**Primary Dependencies**: Spring Boot 4.2.0 (`starter-webmvc`, `-thymeleaf`, `-data-jpa`, `-validation`, `-liquibase`), springdoc-openapi 3.3.0,
`com.anthropic:anthropic-java` 3.22.0, Bucket4j 8.23.0 + Caffeine 3.3.1

**Storage**: PostgreSQL 16; Liquibase (changesety SQL, master z `includeAll`), Hibernate `ddl-auto=validate`

**Testing**: JUnit 5, AssertJ, Mockito, MockMvc, Testcontainers 2.0.5 (`@ServiceConnection`, `postgres:16-alpine`), WireMock 3.13.2, JaCoCo (≥ 80% dla `question`, `draw`, `practice`, `claude`), Awaitility (w razie potrzeby)

**Target Platform**: serwer Linux w Dockerze (docker-compose: aplikacja + PostgreSQL)

**Project Type**: web-service (monolit z widokami SSR i REST)

**Performance Goals**: pojedyncza instancja, kilku równoczesnych użytkowników; losowanie i przeglądanie bez AI: p95 odpowiedzi serwera < 500 ms przy banku do 5000 pytań (test T098); generowanie/ocena do kilkunastu sekund (limit czasu 60 s)

**Constraints**: działanie bez JavaScriptu; interfejs PL/EN (`messages*.properties`, ciasteczko `lang`, domyślnie PL); zestawy jednojęzyczne; funkcje bez AI działają bez klucza; limit AI 3/min (generowanie) i 10/min (ocena) na IP; brak logowania; sesje kasowane po 90 dniach

**Scale/Scope**: setki–tysiące pytań, kilkadziesiąt zestawów; 6 ekranów z makiet + 7 bez makiety (start treningu, dodanie i edycja pytania, dodanie i edycja kategorii, strony błędów, „sesja wygasła lub nie istnieje”), każdy w 2 językach; ~27 endpointów REST

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Zasada | Ocena | Uwagi |
|---|---|---|
| I. Spec źródłem prawdy | PASS | Rozbieżności `project_spec/` ↔ spec.md wypisane w [research.md §3](research.md) (D1–D20); niepotwierdzone założenia A3–A6 oznaczone jawnie (A1, A2 rozstrzygnięte) |
| II. Bramki zatwierdzeń | PASS | Zmiany schematu, API, zależności (Caffeine, Awaitility, JaCoCo) zatwierdzone przez użytkownika 2026-12-14. Druga runda (2026-12-14): język losowania i podmiany, `PUT`/`DELETE /api/categories/{slug}`, ekrany kategorii i przełącznik języka w nagłówku (dodatek do makiet) zatwierdzone przez użytkownika; brak nowych zależności (i18n z Spring). Trzecia runda (2026-12-14): `question.time_minutes not null` (schemat, changeset 001), zmiana języka pytania spoza zestawów (API), przycisk „Trenuj na tym zestawie” na `/sets/{id}` (kontrakt MVC) zatwierdzone przez użytkownika (D15–D19) |
| III. Test-first, realna infrastruktura | PASS | Plan zgodny z `test.md`: Testcontainers PostgreSQL, stub/WireMock dla AI, testy `live` tylko ręcznie, brak H2 |
| IV. Architektura warstwowa, pakiety wg funkcji (v1.2.0) | PASS | Pakiety funkcjonalne z podpakietami tematycznymi, wyjątki w `exception/`; SDK tylko w `claude/`; encje nie wychodzą poza serwisy. Poprawka 1.1.0 → 1.2.0 zatwierdzona przez użytkownika 2026-12-15 |
| V. Logika deterministyczna w kodzie | PASS | `ScoringPolicy` w kodzie; dane użytkownika w znacznikach XML; walidacja odpowiedzi modelu |
| VI. Tylko migracje | PASS | Liquibase; żaden changeset nie jest jeszcze zatwierdzony, więc zmiany Δ trafiają do `001`/`005`; identyfikatory z sekwencji (`003-id-sequences`, review PR #3) |
| VII. Bezpieczeństwo | PASS | Brak sekretów w repo/logach, walidacja wejść, `th:text`; CSRF: znane ograniczenie w README (brak Spring Security) |
| VIII. Małe zmiany, języki (v1.1.0) | PASS | Kod i commity po angielsku; UI PL/EN z wyborem użytkownika, wszystkie teksty w `messages*.properties`; treść pytań PL lub EN. Poprawka konstytucji 1.0.0 → 1.1.0 zatwierdzona przez użytkownika 2026-12-14 |

**Po Fazie 1**: ponowna ocena, bez naruszeń. Brak wpisów w Complexity Tracking.

## Project Structure

### Documentation (this feature)

```text
specs/001-interview-bank/
├── plan.md              # ten plik
├── research.md          # Faza 0: wersje, decyzje, rozbieżności
├── data-model.md        # Faza 1: encje, schemat (Δ względem database.md)
├── quickstart.md        # Faza 1: uruchomienie i scenariusze walidacji
├── contracts/
│   ├── rest-api.md      # REST /api/** (Δ względem api.md)
│   ├── mvc-pages.md     # strony MVC i mapowanie na makiety
│   └── claude-gateway.md# kontrakt wewnętrzny ClaudeGateway
├── checklists/requirements.md
└── tasks.md             # Faza 2 (/speckit-tasks, nie tworzone tutaj)
```

Dokumenty projektowe (źródło szczegółów, nie kopiowane): `.claude/.project_spec/` (`api.md`, `database.md`, `claude_integration.md`, `frontend.md`, `test.md`, `mockups/`).

### Source Code (repository root)

Pojedynczy projekt Maven (`interview-bank`), pakiety według funkcji; wewnątrz funkcji warstwy `web` (kontrolery MVC/REST, DTO), `service`, `persistence`.
W obrębie funkcji klasy grupowane tematycznie w podpakiety; wyjątki w podpakiecie `exception` (konstytucja IV, 1.2.0).
Pakiet bazowy `com.interviewbank` (potwierdzony przez użytkownika 2026-12-14).

```text
pom.xml, mvnw, mvnw.cmd, .mvn/
Dockerfile, docker-compose.yml, .github/workflows/ci.yml, README.md
src/main/java/com/interviewbank/
├── InterviewBankApplication.java
├── category/        # kategorie: dodanie, zmiana nazwy, usuwanie pustej; web, service, persistence
├── question/        # pytania: CRUD, edycja/wycofanie/przywracanie, ContentHasher, generowanie (QuestionGenerationService)
├── draw/            # losowanie (DrawStrategy), zestawy, podmiana, eksport (Markdown/JSON)
├── practice/        # sesje, odpowiedzi, pominięcie, ScoringPolicy, podsumowanie, zadanie retencji
├── claude/          # ClaudeGateway, ClaudeGatewayImpl, ClaudeProperties, ClaudeRequest; prompt/ (PromptTemplates), exception/ (wyjątki); jedyny pakiet z SDK
└── common/          # exception/ (wyjątki domenowe), web/ (ProblemDetail handler, layout), ratelimit/ (filtr + Bucket4j/Caffeine), concurrency/ (blokada „w toku"), i18n/ (LocaleResolver, przełącznik)
src/main/resources/
├── application.yml
├── messages.properties, messages_en.properties   # teksty interfejsu PL (bazowe) i EN
├── db/changelog/db.changelog-master.yaml
├── db/changelog/changes/{001-init-schema,002-seed-categories,003-id-sequences,004-question-set,005-practice}.sql
├── prompts/{generate-questions,evaluate-answer}.txt
├── templates/{layout.html,fragments/,categories/,questions/,draw/,sets/,practice/,error/}
└── static/css/app.css
src/test/java/com/interviewbank/   # *Test (jednostkowe), *IT (integracyjne), AbstractPostgresIT, TestInterviewBankApplication
```

**Structure Decision**: jeden moduł Maven; podział funkcjonalny zgodny z `test.md` (pakiety `question`, `draw`, `practice`, `claude`) plus `category` i `common`.
Pakiety `web` wewnątrz funkcji zwracają DTO; encje JPA nie opuszczają `service` (konstytucja IV).

## Phase Summary

- **Phase 0** → [research.md](research.md): wersje zweryfikowane, decyzje D1–D20, interfejs PL/EN (§7), ryzyka do sprawdzenia w pierwszych zadaniach (Jackson 2/3, Testcontainers 2.x, structured outputs, parametr `temperature`).
- **Phase 1** → [data-model.md](data-model.md), [contracts/](contracts/), [quickstart.md](quickstart.md).
- **Phase 2** (poza tym poleceniem): `/speckit-tasks`.

## Complexity Tracking

Brak naruszeń konstytucji do uzasadnienia.
