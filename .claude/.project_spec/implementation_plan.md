# Plan implementacji

Plan jest pocięty na kroki: każdy krok ma osobny plik w [plan/](plan/) z listą plików do przeczytania, zadaniami, pytaniami do użytkownika i Definition of Done. Bieżący stan: [plan/progress.md](plan/progress.md).

Zasady:

- Jeden krok na sesję; po zakończeniu kroku zaktualizować `progress.md` i rozpocząć nową sesję (`/clear`).
- Kolejny krok zaczyna się dopiero, gdy poprzedni spełnia DoD, `mvn verify` jest zielony, a agent `step-verifier` (`.claude/agents/step-verifier.md`) zwrócił werdykt ZGODNY lub użytkownik zaakceptował uwagi.
- Każdy krok kończy się działającą aplikacją i osobnym commitem (na prośbę użytkownika).

| Krok | Zakres | Plik |
|---|---|---|
| 0 | Weryfikacja wersji i przygotowanie | [plan/00-verify-versions.md](plan/00-verify-versions.md) |
| 1 | Szkielet projektu i infrastruktura | [plan/01-skeleton.md](plan/01-skeleton.md) |
| 2 | CI (GitHub Actions) | [plan/02-ci.md](plan/02-ci.md) |
| 3 | Kategorie i pytania (bez Claude) | [plan/03-categories-questions.md](plan/03-categories-questions.md) |
| 4 | Integracja z Claude: `ClaudeGateway` | [plan/04-claude-gateway.md](plan/04-claude-gateway.md) |
| 5 | Generowanie pytań | [plan/05-question-generation.md](plan/05-question-generation.md) |
| 6 | Losowanie zestawów i eksport | [plan/06-draw-export.md](plan/06-draw-export.md) |
| 7 | Widoki Thymeleaf: kategorie, pytania, losowanie | [plan/07-views-bank.md](plan/07-views-bank.md) |
| 8 | Tryb treningowy: backend | [plan/08-practice-backend.md](plan/08-practice-backend.md) |
| 9 | Tryb treningowy: widoki | [plan/09-practice-views.md](plan/09-practice-views.md) |
| 10 | Domknięcie | [plan/10-finish.md](plan/10-finish.md) |

## Rozszerzenia (poza zakresem, po ukończeniu planu)

- Streaming SSE przy generowaniu.
- Prompt caching stałych system promptów.
- Wybór języka pytań (PL/EN).
- Uwierzytelnianie (Spring Security) i CSRF; role rekruter/kandydat.
- Eksport PDF po stronie serwera.
- Ponowne odpowiedzi na to samo pytanie w sesji z historią prób.
