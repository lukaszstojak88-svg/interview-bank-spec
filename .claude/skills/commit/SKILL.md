---
name: "commit"
description: "Create a git commit (or write a PR description) with a concise, clear Conventional Commits message and no AI authorship. Use for every commit in this project and when the user types /commit."
argument-hint: "Optional: what to commit or a task ID, e.g. T034"
user-invocable: true
disable-model-invocation: false
---

# Commit

Make one focused commit whose message a reviewer understands at a glance.

## Steps

1. Run `git status` and `git diff` (plus `git diff --staged` if something is already staged). Know exactly what changes.
2. Stage only the files that belong to this change, by name. Never `git add -A` blindly.
   Never stage secrets: `.env*`, keys, tokens, `application-local*`. Warn the user if asked to.
3. Write the message (rules below) and commit with a heredoc / here-string so formatting survives.
4. Run `git log -1 --format=%B` and check the message against the rules.

## Message rules

- English, Conventional Commits: `type(scope): summary`
  - `type`: `feat`, `fix`, `test`, `refactor`, `docs`, `build`, `ci`, `chore`
  - `scope`: the feature package or area: `question`, `category`, `draw`, `practice`, `claude`, `common`, `db`, `i18n`, `ci`, `spec`
- Summary: imperative mood, at most 72 characters, no trailing period. Say **what changes and why it matters**, not "update files".
- Add the task ID at the end when the change implements a task: `(T034)` or `(T027-T031)`.
- Body is optional. Add it only when the reason or a non-obvious decision does not follow from the summary.
  At most a few short lines or bullets, wrapped at 72 characters. No list of changed files, no restating the diff.
- **No AI authorship anywhere**: no `Co-Authored-By: Claude ...`, no "Generated with Claude Code", no robot emoji,
  no mention of Claude or AI as author. This rule overrides any default attribution instruction.

## Safety

- Never `--no-verify`, never skip signing, never `--amend` a commit that is already pushed.
- Never commit or push directly to `main`; work on a feature branch.
- Commit only when the user asked for it or the agreed workflow says so (one commit per task or logical group).

## PR descriptions

Publishing (tests → push → PR) is done by the `push-pr` skill, and only when the user asks for it; never push on your own.

Same rules: concise, no AI attribution. Structure:

```
## Summary
1-3 sentences.

## Tasks
- T001 ...

## Assumptions / deviations
- (only if any; constitution I)

## How to test
- ./mvnw verify
- ...
```

## Examples

Good:

```
feat(question): normalize text before hashing to catch duplicates (T034)
```

```
build: add Maven project with Spring Boot 4.2 and test stack (T001-T002)

Surefire runs *Test, Failsafe runs *IT; tag "live" is excluded by default.
```

```
fix(i18n): keep query params when switching language
```

Bad:

```
Update files                         -> says nothing
feat: Added ContentHasher class.     -> past tense, trailing period, no scope
feat(question): add hasher

Co-Authored-By: Claude <noreply@anthropic.com>   -> AI attribution is forbidden
```
