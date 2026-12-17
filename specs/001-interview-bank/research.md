# Badania (Faza 0): Interview Bank

**Data**: 2026-12-14 | **Spec**: [spec.md](spec.md) | **Plan**: [plan.md](plan.md)

Źródła: Maven Central (wersje), dokumentacja Spring Boot 4.0 i SDK `anthropics/anthropic-sdk-java` (Context7),
dokumenty projektowe w `.claude/.project_spec/` (dalej: `project_spec/`), dokumentacja Spring Framework (i18n). Aktualizacja 2026-12-14 po wyjaśnieniach i konstytucji 1.1.0: D11–D14, sekcja 7. Wszystkie `NEEDS CLARIFICATION`
z kontekstu technicznego są rozstrzygnięte poniżej; elementy do weryfikacji w kodzie oznaczono **[weryfikuj]**.

## 1. Wersje i stack

| Element | Decyzja | Uwagi |
|---|---|---|
| Java | 21 (LTS) | z wymagań |
| Spring Boot | **4.2.0** (najnowsza stabilna na Maven Central, 2026-12-14) | Boot 4: nowe, modularne startery (patrz niżej) |
| Maven | Wrapper (`./mvnw`) | z wymagań |
| PostgreSQL | 16 (`postgres:16-alpine`, przypięte) | z wymagań |
| Liquibase | przez `spring-boot-starter-liquibase`; changesety w SQL, master `db.changelog-master.yaml` z `includeAll` | zgodnie z `database.md` |
| Hibernate/JPA | `spring-boot-starter-data-jpa`, `ddl-auto=validate` | jsonb przez `@JdbcTypeCode(SqlTypes.JSON)` **[weryfikuj]** |
| Widoki | `spring-boot-starter-thymeleaf`, bez JS-frameworka | |
| REST/MVC | `spring-boot-starter-webmvc` (w Boot 4 `starter-web` jest oznaczony jako przestarzały) | |
| Walidacja | `spring-boot-starter-validation` | |
| OpenAPI | `springdoc-openapi-starter-webmvc-ui` **3.3.0** | linia 3.x dla Boot 4 **[weryfikuj kompatybilność przy starcie]** |
| SDK AI | `com.anthropic:anthropic-java` **3.22.0** | patrz sekcja 2 |
| Limity | `com.bucket4j:bucket4j_jdk17-core` **8.23.0** + `caffeine` **3.3.1** | Caffeine zatwierdzona przez użytkownika |
| Testy | `spring-boot-starter-test`, `spring-boot-starter-webmvc-test`, AssertJ, Mockito | MockMvc: pakiet `org.springframework.boot.webmvc.test.autoconfigure` (zmiana względem Boot 3) |
| Testcontainers | **2.0.5**, artefakty `testcontainers-postgresql`, `testcontainers-junit-jupiter` + `spring-boot-testcontainers` | w 2.x zmieniły się nazwy artefaktów i pakiet `PostgreSQLContainer` (bez generyka) **[weryfikuj]** |
| WireMock | `org.wiremock:wiremock-standalone` **3.13.2** (stabilna; 4.x tylko beta) | dla testów `ClaudeGatewayImpl` |
| Awaitility | 4.4.0 | zatwierdzona; zakres test, tylko jeśli potrzebna |
| JaCoCo | wtyczka 0.8.16, próg 80% linii dla `question`, `draw`, `practice`, `claude` | zatwierdzona; próg do weryfikacji po pierwszych krokach (`test.md`) |
| CI | GitHub Actions: `./mvnw -B -ntp verify`, Temurin 21, bez klucza AI | z `test.md` |

**Decision**: stack jak wyżej. **Rationale**: zgodny z listą użytkownika; wersje zweryfikowane na dziś.
**Alternatives**: Boot 3.5.x (starsza linia, odrzucona: użytkownik prosi o najnowszą stabilną); WireMock 4 beta (odrzucona: niestabilna).

**Ryzyko Boot 4 / Jackson**: Boot 4 domyślnie używa Jacksona 3, a anthropic-java używa Jacksona 2 (`com.fasterxml`).
Biblioteki mogą współistnieć; Jackson 2 jest wyłącznie wewnętrzny dla modułu `claude`, a typy odpowiedzi (rekordy) nie
wychodzą poza ten moduł z adnotacjami Jacksona. **[weryfikuj w pierwszym zadaniu: start kontekstu + test gateway]**

## 2. Integracja z Claude (anthropic-java 3.22.0)

- Klient: `AnthropicOkHttpClient.builder().apiKey(...).timeout(Duration).maxRetries(n).build()`; klucz z
  `ANTHROPIC_API_KEY`. Brak klucza nie blokuje startu: bean gatewaya raportuje „niedostępny" → 503 (zgodnie z `claude_integration.md`).
- Model: stała SDK `Model.CLAUDE_SONNET_5_5` (`claude-sonnet-5-5`) jako domyślny, nadpisywalny `CLAUDE_MODEL`.
  **Decision**: Sonnet 5.5 (równowaga jakości i kosztu dla generowania i oceny). **Alternatives**: Haiku 5.5 (taniej, słabsza ocena), Opus 5.5 (drożej).
- Structured outputs: SDK ma `StructuredMessageCreateParams<T>` z `outputType(Class<T>)` i `StructuredMessage<T>`,
  który deserializuje JSON do klasy. **Decision**: użyć tego mechanizmu w `ClaudeGatewayImpl.completeJson`, z walidacją
  Bean Validation po stronie aplikacji (model może zwrócić poprawny schemat, ale zły zakres). Fallback z `claude_integration.md`
  (instrukcja w prompcie + parsowanie pierwszego bloku tekstowego) tylko jeśli structured outputs nie działa z wybranym modelem **[weryfikuj w teście live]**.
- Ponowienia: SDK domyślnie ponawia (`maxRetries = 2`) przy błędach połączenia, 408, 409, 429 i 5xx. **Decision**:
  `app.claude.max-retries` ustawia `maxRetries` klienta; ponowienie po błędzie walidacji treści (`max-validation-retries: 1`) robi gateway.
- Wyjątki SDK → nasze: `RateLimitException`, `OverloadedException`, `ServiceUnavailableException`, `GatewayTimeoutException`,
  `InternalServerException` i `AnthropicIoException` (timeout/połączenie) → `ClaudeUnavailableException` (503);
  pozostałe `AnthropicServiceException` → `ClaudeApiException` (502); `AnthropicInvalidDataException` lub błąd walidacji po
  ponowieniu → `ClaudeResponseInvalidException` (502).
- `temperature`: konfiguracja z `claude_integration.md` (0.8 generowanie, 0.0 ocena). **Rozstrzygnięte 2026-12-17 (decyzja użytkownika)**: obecne modele nie przyjmują `temperature` (`claude-sonnet-5-5`: inna niż domyślna wartość → 400; od wersji API `2026-10-21` błąd na każdym modelu), a `MessageCreateParams` w anthropic-java nie ma tego pola. Parametr usunięty z konfiguracji; zamiast niego `output_config.effort` na operację: `app.claude.effort-generate` (domyślnie `medium`) i `effort-evaluate` (domyślnie `low`). Różnorodność pytań zapewnia prompt (lista istniejących pytań), powtarzalność oceny: walidator i `ScoringPolicy` w kodzie.
- Tylko pakiet `claude/` importuje klasy `com.anthropic.*` i Jacksona 2 (konstytucja IV).

## 3. Decyzje wynikające ze specyfikacji (rozbieżności względem `project_spec/`)

Zasada I konstytucji: spec.md wygrywa. Zmiany schematu/API/zależności zatwierdził użytkownik w tej sesji (2026-12-14).

| # | Spec | `project_spec/` | Decyzja w planie |
|---|---|---|---|
| D1 | FR-041: wybór języka PL/EN | brak pola `language`; prompty „po polsku" | kolumna `question.language` (`PL`/`EN`; domyślne `PL` w bazie zostaje bez zmian, ale aplikacja zawsze zapisuje język jawnie); pole `language` w tworzeniu, generowaniu, losowaniu, a gdy go brak, przyjmowany jest język żądania (D11); filtr w liście; prompt generowania parametryzowany językiem |
| D2 | FR-006/006a: edycja i przywracanie | tylko `DELETE` (dezaktywacja) | `PUT /api/questions/{id}`, `POST /api/questions/{id}/restore`, `includeInactive` na liście; edycja przelicza `content_hash` (duplikat → 409) |
| D3 | FR-024a: adres sesji nie do odgadnięcia | numeryczne `id` w ścieżkach | kolumna `practice_session.public_id` (UUID v4), używana w całym API i MVC; numeryczny `id` wyłącznie wewnętrznie |
| D4 | FR-024b: usuwanie po 90 dniach | brak | `last_activity_at` w sesji; zadanie `@Scheduled` kasujące sesje starsze niż `app.practice.retention-days` (domyślnie 90) razem z odpowiedziami; wygasła sesja → strona „sesja wygasła lub nie istnieje" (REST: 404 `ProblemDetail`, patrz D18) |
| D5 | FR-026/030: pominięcie = 0 pkt | brak endpointu pomijania | `POST /api/practice/sessions/{id}/skip`; `practice_answer.status` (`ANSWERED`/`SKIPPED`), `answer_text` nullable tylko dla `SKIPPED`, wynik 0 |
| D6 | FR-010: licznik odrzuconych | odpowiedź generowania bez `rejected` | pole `rejected` w odpowiedzi generowania |
| D7 | FR-038: 3 gen./min i 10 oceny/min | jeden limit 20/min | dwa kubełki na IP: `app.rate-limit.generate-per-minute: 3`, `evaluate-per-minute: 10` |
| D8 | FR-042: bank pusty | opcjonalne dane demo | bez danych demo; puste ekrany z instrukcją (FR-042). Changeset `002` tylko kategorie |
| D9 | FR-012: brak podwójnego wysłania także bez JS | blokada przycisku (JS) | oprócz JS: blokada „w toku" po stronie serwera na klucz IP + operacja (generowanie tej samej kategorii; ocena tej sesji); drugie żądanie → 409 / komunikat |
| D10 | Makiety w `.spec/mockups/` | makiety w `.claude/.project_spec/mockups/` | lokalizacja rzeczywista: `.claude/.project_spec/mockups/`; FR-032 odnosi się do tych plików |
| D11 | FR-031/FR-043: interfejs PL/EN z przełącznikiem; konstytucja 1.1.0 | `frontend.md`: teksty po polsku wpisane w szablony | wszystkie teksty w `messages.properties` (PL) i `messages_en.properties`; `#{...}` w szablonach; język żądania z ciasteczka `lang`, domyślnie PL (sekcja 8) |
| D12 | FR-014/FR-020: zestaw jednojęzyczny, domyślnie język interfejsu; podmiana zachowuje język | brak języka w losowaniu | `language` w losowaniu filtruje **wszystkich** kandydatów (także przy uzupełnianiu braków); brak pola = język żądania; podmiana szuka zamiennika o tej samej kategorii, trudności i języku |
| D13 | FR-002: zmiana nazwy i usuwanie pustej kategorii, ekrany | tylko `GET`/`POST /api/categories` | `PUT /api/categories/{slug}` (nazwa, opis; `slug` niezmienny), `DELETE /api/categories/{slug}` (204; 409, gdy kategoria ma jakiekolwiek pytania); ekrany MVC `categories/new` i `categories/edit`. Klucz obcy `question.category_id` bez kaskady zabezpiecza to samo w bazie |
| D14 | FR-009: parafrazy (wyjaśnienie z 2026-12-14) | `database.md`: deduplikacja nie wykrywa parafraz | bez zmian względem `database.md`: hash wg FR-007; lista istniejących pytań w prompcie; `skippedDuplicates` liczy tylko kolizje hasha |
| D15 | FR-003: czas wymagany (decyzja 2026-12-14) | `database.md`: `time_minutes` nullable | `time_minutes not null` z checkiem 1–60 w changesecie 001; `timeMinutes` wymagane w `POST`/`PUT /api/questions` |
| D16 | FR-006a: zmiana języka pytania (decyzja 2026-12-14) | język niezmienny | `PUT /api/questions/{id}` przyjmuje opcjonalne `language`; zmiana dozwolona tylko, gdy pytanie nie występuje w `question_set_item` (inaczej 409). Bez zmian schematu |
| D17 | FR-004: liczniki kategorii (decyzja 2026-12-14) | niejednoznaczne | `questionCount` i `byDifficulty` liczą tylko `active = true` |
| D18 | FR-024b: nieznana i wygasła sesja (decyzja 2026-12-14) | wygasła → 404 | obie sytuacje: ta sama strona „sesja wygasła lub nie istnieje” i to samo 404; brak śladu usuniętych sesji |
| D19 | FR-024: trening na istniejącym zestawie (zatwierdzone 2026-12-14, konstytucja II) | brak ścieżki w UI | przycisk „Trenuj na tym zestawie” na `/sets/{id}` → `POST /practice` z `questionSetId`, zawsze nowa sesja; REST bez zmian (`questionSetId` już obsługiwany) |
| D20 | SC-008 i cel wydajności z planu (decyzja 2026-12-14) | brak pomiaru | SC-008: test live T094, stałe 5 × 10 pytań, odsetek w raporcie, poniżej 90% ostrzeżenie bez porażki (wynik statystyczny na prawdziwym AI). Wydajność: test T098 na Testcontainers z 5000 pytań, p95 < 500 ms, próg konfigurowalny z zapasem dla CI |

## 4. Algorytm losowania: determinizm

- Kandydaci sortowani po `id` przed próbkowaniem, żeby wynik zależał tylko od seeda i stanu banku, a nie od kolejności w bazie.
- `new java.util.Random(seed)`: algorytm `Random` jest zdefiniowany w specyfikacji JDK, więc ten sam seed daje ten sam ciąg na różnych wersjach Javy. Tasowanie: `Collections.shuffle(list, rnd)` tym samym generatorem.
- Pytania wycofane i wykluczone nie wchodzą do kandydatów; edycja treści nie zmienia ich `id`, więc nie wpływa na skład zestawu (FR-006a).
- Test powtarzalności: dwa losowania z tym samym seedem na tym samym stanie banku dają identyczne listy `id` (SC-002).

## 5. Wynik punktowy i odporność na manipulację

- `ScoringPolicy` jako czysta klasa bez zależności; wagi z `app.scoring.*` (domyślnie 1.0 / 0.5 / 0 / kara 15). Pominięte pytanie: wynik 0, bez wywołania AI.
- Odpowiedź kandydata trafia do promptu w `<answer>` z usuniętymi sekwencjami zamykającymi (`PromptTemplates`); model nie zwraca liczby; red flagi filtrowane do listy pytania; lista kryteriów w odpowiedzi musi odpowiadać liście (konstytucja V).
- Snapshot oceny w `practice_answer.evaluation` zawiera tekst kryteriów w chwili oceny, więc późniejsza edycja pytania nie zmienia historycznych ocen.

## 6. Limity wywołań

- Dwa kubełki Bucket4j na adres IP, trzymane w `Caffeine` (maks. rozmiar i `expireAfterAccess`), żeby mapa nie rosła bez końca.
- Filtr obejmuje wyłącznie ścieżki wywołujące AI: generowanie (REST i MVC) i ocena odpowiedzi (REST i MVC); pomijanie pytania nie wywołuje AI i nie jest limitowane.
- Adres IP z `request.getRemoteAddr()`; `X-Forwarded-For` tylko po jawnym włączeniu w konfiguracji.
- 429 + `Retry-After` (REST), komunikat z czasem oczekiwania (MVC).

## 7. Interfejs w dwóch językach (FR-043)

Źródło: dokumentacja Spring Framework (Context7, `LocaleResolver`).

- **Decision**: `CookieLocaleResolver("lang")` z `setDefaultLocale(pl)` i długim `cookieMaxAge` (np. 365 dni) oraz `LocaleChangeInterceptor` z `paramName = "lang"`, zarejestrowany dla wszystkich ścieżek MVC. Przełącznik w nagłówku `layout.html` to dwa zwykłe linki do bieżącego adresu z `?lang=pl` / `?lang=en` (z zachowaniem pozostałych parametrów zapytania), więc działa bez JS. Ustawiony domyślny język sprawia, że nagłówek `Accept-Language` jest ignorowany (pierwsza wizyta zawsze po polsku).
- Teksty: `src/main/resources/messages.properties` (PL, wartość bazowa) i `messages_en.properties`; Spring Boot konfiguruje `MessageSource` automatycznie (`spring.messages.basename=messages`, UTF-8). Komunikaty Bean Validation i `ProblemDetail` (`title`, `detail`) z tego samego źródła, w języku żądania.
- Domyślny język treści pytań (FR-041) = język żądania (`LocaleContextHolder`). W REST klient może przekazać ciasteczko `lang`; bez niego obowiązuje PL. Jawne pole `language` zawsze wygrywa.
- Nie tłumaczymy: treści pytań, nazw i opisów kategorii, odpowiedzi kandydata i wyników oceny AI (te są w języku pytania, FR-027).
- Eksport Markdown i wersja do druku: nagłówki sekcji („Punkty dobrej odpowiedzi”, „Red flags”…) w języku żądania; JSON ma stałe klucze i nie zależy od języka.
- Test kompletności (SC-009): test jednostkowy porównujący zbiory kluczy obu plików oraz test MockMvc renderujący każdy ekran w obu językach i sprawdzający brak znaczników `??klucz??` (Thymeleaf oznacza nimi brakujące klucze).
- **Alternatives**: `AcceptHeaderLocaleResolver` (odrzucony: brak przełącznika i zapamiętania), język w ścieżce `/en/...` (odrzucony: podwaja routing i zmienia adresy zestawów i sesji), sesja HTTP (odrzucona: aplikacja jest bezstanowa, wybór ma przetrwać zamknięcie przeglądarki). Bez nowych zależności.

## 8. Otwarte punkty do potwierdzenia przez użytkownika (nie blokują planu)

Oznaczone jako niepotwierdzone założenia (konstytucja I):

- **A1** ~~Pakiet bazowy Javy~~: potwierdzone przez użytkownika 2026-12-14: `com.interviewbank` (artifact `interview-bank`).
- **A2** ~~Język komentarza i feedbacku z oceny~~: rozstrzygnięte w specu (FR-027: język treści pytania).
- **A3** Ekrany bez makiety dodane przez specyfikację edycji (FR-006): `GET/POST /questions/{id}/edit`, `POST /questions/{id}/withdraw`, `POST /questions/{id}/restore`, w stylu `questions/new`. To odpowiedniki zatwierdzonych zmian REST po stronie MVC. Ekrany kategorii (D13) zatwierdzone przez użytkownika 2026-12-14.
- **A6** Ciasteczko `lang` jest ustawiane tylko po kliknięciu przełącznika (nie przy pierwszej wizycie); nie zawiera danych osobowych, więc nie wymaga zgody.
- **A4** Zadanie czyszczące (`@Scheduled`, raz na dobę) i serwerowa blokada „w toku" (D9) to drobne mechanizmy wynikające z FR-024b i FR-012, bez nowych zależności.
- **A5** Wartości `app.claude.timeout` (60 s), `max-retries` (2) i `max-validation-retries` (1) przejęto z `claude_integration.md` bez zmian.
