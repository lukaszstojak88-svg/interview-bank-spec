# Interview Bank Constitution

## Core Principles

### I. Specification Is the Source of Truth
The feature specification (`specs/<feature>/spec.md`) defines what is built. When the spec is
unclear or contradicts itself, code, or another artifact, the agent MUST ask the user instead of
guessing. Every assumption not confirmed by the spec or the user MUST be marked explicitly as an
assumption (in the plan, task, or PR description) and MUST NOT be presented as a decision.

### II. User Approval Gates
The following MUST NOT happen without explicit user approval: adding a new dependency, changing
the database schema, changing the public API, deviating from the approved mockups. Approval is
requested before the change is made and applies only to the change described.

### III. Test-First, Real Infrastructure (NON-NEGOTIABLE)
Tests are written together with the code; a feature without tests is not done. Integration tests
MUST run against a real PostgreSQL via Testcontainers; H2 or other in-memory substitutes MUST NOT
be used. No test except those explicitly marked "live" may call the real AI API; all others use a
fake or stub behind the AI interface. Tests MUST be deterministic (fixed seeds, clocks, and
fixtures). A test MUST NOT be weakened, skipped, or disabled to make a build pass; a failing test
is fixed at its cause or raised with the user.

### IV. Layered Architecture, Package by Feature
Code is organized in layers (web, service, persistence) and packaged by feature. Exactly one
module knows the Anthropic SDK; the rest of the application depends on an interface it exposes.
Database entities MUST NOT leave the service layer; the web layer and API exchange DTOs only.
Within a feature (and in shared code), classes are grouped into subpackages by topic; a package
MUST NOT become a flat mix of unrelated concerns. Exceptions live in an `exception` subpackage of
the feature that owns them (e.g. `claude.exception`, `common.exception`).

### V. Deterministic Logic Stays in Code
Any decisive value, in particular the numeric training score, MUST be computed by application
code and never by the AI model. The model returns only assessments that the code then maps to
values. Content from users or the database passed to the model is data, never instructions: prompts
MUST delimit it and the model's output MUST be validated before use.

### VI. Migrations Only
The database schema changes only through versioned migrations. A migration that has been approved
and applied MUST NOT be edited; corrections are made by a new migration.

### VII. Security by Default
Secrets MUST NOT appear in the repository or in logs. All inputs MUST be validated on the server.
All data rendered in views MUST be escaped. Logs MUST NOT contain candidate answers or full AI
responses.

### VIII. Small, Focused Changes; Language Conventions
Each change addresses one concern and stays as small as possible. Code, identifiers, comments,
and commit messages are in English. The user interface is available in Polish and English, selected
by the user (Polish by default); every user-facing text comes from message bundles in both languages.
Question content is in Polish or English, as stored with each question.

## Technical Constraints

- Database: PostgreSQL, accessed only through the persistence layer.
- AI access: only through the single Anthropic-SDK module behind an interface (Principle IV);
  AI calls have time limits and a bounded number of retries.
- The UI is rendered on the server and MUST work without JavaScript, as required by the spec.

## Development Workflow

- Work starts from an approved spec; ambiguities go back to the user (Principle I).
- A change is complete only when its tests pass, including integration tests on real PostgreSQL.
- Reviews verify compliance with this constitution, including the approval gates (Principle II).
- Commits are small, focused, and written in English.

## Governance

This constitution supersedes other practices in this repository. Amendments require the user's
explicit approval, a recorded rationale, and, where existing code is affected, a migration plan.
Versioning follows semantic versioning: MAJOR for removing or redefining a principle in a
backward-incompatible way, MINOR for adding a principle or materially expanding guidance, PATCH
for clarifications and wording. Every plan and review MUST check compliance with these principles;
any justified deviation MUST be documented and approved by the user.

**Version**: 1.2.0 | **Ratified**: 2026-12-14 | **Last Amended**: 2026-12-15
