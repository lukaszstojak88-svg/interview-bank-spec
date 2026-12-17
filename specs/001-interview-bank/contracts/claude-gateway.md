# Kontrakt wewnętrzny: `ClaudeGateway`

**Podstawa**: `.claude/.project_spec/claude_integration.md`. Jedyny interfejs do usługi AI; tylko pakiet `claude/` zna SDK `anthropic-java` (konstytucja IV).

```java
public interface ClaudeGateway {
    <T> T completeJson(ClaudeRequest request, Class<T> responseType);
}

public record ClaudeRequest(String operation, String system, String user,
                            ClaudeEffort effort, int maxTokens) {}

public enum ClaudeEffort { LOW, MEDIUM, HIGH, XHIGH, MAX }  // output_config.effort
```

## Gwarancje

1. Zwraca zwalidowany (Bean Validation) rekord albo rzuca jeden z wyjątków:
   - `ClaudeUnavailableException` → 503 (brak klucza, timeout, połączenie, 429/5xx po wyczerpaniu ponowień SDK),
   - `ClaudeApiException` → 502 (inny błąd API),
   - `ClaudeResponseInvalidException` → 502 (niepoprawna odpowiedź po `max-validation-retries`).
2. Nie loguje promptów ani odpowiedzi; loguje: operację, model, czas, tokeny wejścia/wyjścia, wynik walidacji (FR-040).
3. Klucz API tylko z `ANTHROPIC_API_KEY`; nigdy w odpowiedzi, logach ani repozytorium (FR-036).
4. Brak klucza nie blokuje startu aplikacji.

## Operacje

| `operation` | Wejście (w znacznikach XML, dane nie polecenia) | Wyjście |
|---|---|---|
| `generate-questions` | kategoria (nazwa, opis), liczba, trudność/`MIXED`, seniority, **język (PL/EN) Δ**, do 100 istniejących pytań z poleceniem unikania powtórzeń i parafraz (system odrzuca tylko duplikaty wg FR-007) | `{questions:[{text, difficulty, goodAnswerPoints[2-6], redFlags[0-4], followUps[0-3], timeMinutes}]}` |
| `evaluate-answer` | treść pytania, **język pytania Δ** (komentarze, feedback i wskazówka w tym języku, FR-027), `goodAnswerPoints`, `redFlags`, odpowiedź kandydata w `<answer>` | `{points:[{point,status,comment}], redFlagsHit[], feedback, betterAnswerHint}` |

Model **nie zwraca** liczbowego wyniku. Walidacja po stronie aplikacji (generowanie): liczba ≤ żądanej, poprawne enumy i długości, przy konkretnej trudności wszystkie pytania tego poziomu; niepoprawne pytania odrzucane pojedynczo (`rejected`).
Walidacja (ocena): lista `points` musi odpowiadać liście kryteriów; nieznane red flagi odrzucane.

## `ScoringPolicy` (kod, nie AI)

`COVERED=1`, `PARTIAL=0.5`, `MISSING=0`; `score = clamp(round(100 × Σ / n − 15 × redFlagsHit), 0, 100)`; wagi w `app.scoring.*`; pominięte pytanie = 0 bez wywołania AI.

## Testowanie

Testy integracyjne: stub `ClaudeGateway` (`@TestConfiguration`, `@Primary`), rejestruje żądania do asercji. `ClaudeGatewayImpl`: WireMock. Testy `@Tag("live")` wyłączone domyślnie.
