---
name: "push-pr"
description: "Publish committed work: run ./mvnw verify, push only if every test passes, then open (or report) the GitHub pull request. Only when the user explicitly asks (e.g. types /push-pr); never on your own."
argument-hint: "[base branch, default main]"
user-invocable: true
disable-model-invocation: true
---

> **Run only on the user's explicit request** (`/push-pr` or a direct ask to push / open a PR).
> Never start it on your own, not even after a finished task or phase: commit locally and tell the user it is ready to publish.

# Push and open a PR

Changes reach GitHub only through this flow: **tests → push → PR**. The user reviews and merges; merging into
`main` is blocked by a ruleset until the CI check `verify` is green.

## 1. Preconditions (stop if any fails)

- Current branch is not `main` (`git branch --show-current`). Never push to `main`.
- Working tree is clean (`git status --short`). If not, commit first with the `commit` skill.
- `gh auth status` succeeds. If `gh` is missing, still do steps 2-3 and finish with the compare link from step 6.

## 2. Run the tests

- Windows: `.\mvnw.cmd -B -ntp verify`; Linux/macOS: `./mvnw -B -ntp verify`. Docker must be running (Testcontainers).
- Any failure (test, JaCoCo threshold, compilation) → **stop. Do not push.** Report the failing tests by name with a
  short excerpt of the assertion, and what you think the cause is.
- Never use `-DskipTests`, `-Dmaven.test.failure.ignore`, `@Disabled` or a weaker assertion to get past this step.

## 3. Push

- `git push -u origin <branch>`.
- If it fails with `SSL certificate problem`, retry with `git -c http.sslBackend=schannel push -u origin <branch>`.
  Never change the user's global git config.
- Never `--force`. `--force-with-lease` only after a rebase and only with the user's explicit consent.

## 4. Pull request

- Base branch: the argument, otherwise `main`. For stacked phase branches use the parent branch.
- If a PR for the branch already exists (`gh pr view <branch> --json url,state`), do not create another one:
  report its link; the push updated it.
- Otherwise write the body to a temp file and run
  `gh pr create --base <base> --head <branch> --title "<title>" --body-file <file>`.
- Title: Conventional Commits style, English, at most 72 characters, e.g. `feat: question bank without AI (T027-T044)`.
- Body (concise, no AI attribution: no "Generated with Claude Code", no `Co-Authored-By`, no robot emoji):

```
## Summary
1-3 sentences: what and why.

## Tasks
- T0xx ...

## Assumptions / deviations / open questions
- only if any (constitution I); otherwise "None"

## How to test
- ./mvnw verify
- manual steps or quickstart scenarios, if relevant
```

## 5. After the PR

- Look once at `gh pr checks <number>` (do not poll in a loop) and give the user the PR link with the CI state.
- **Never merge** the PR and never approve it; the user does that after review.

## 6. Without gh

Give the user the link `https://github.com/<owner>/<repo>/compare/<base>...<branch>?expand=1` and the PR text from step 4,
ready to paste.
