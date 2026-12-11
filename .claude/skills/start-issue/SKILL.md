---
name: start-issue
description: Start and ship work on a Print to App issue from a cloud session (check it is still open, branch, TDD, PR, CI poll, hand-off). Use at the start of any thread that works on a GitHub issue or small batch of issues.
---

# Working an issue in a cloud session

Rules live in `AGENTS.md` and `docs/AGENT-GUIDE.md`; this is the order of steps. If they differ, the docs win (and fix this file).

## 1. Triage before any work (a thread costs about 0.5M tokens to start)

- `gh api repos/spaceklippe/print-to-app/issues/N`: confirm it is open, has a type label, area label and milestone.
- Check it is not already fixed on `main`: `git log origin/main --oneline -20`, grep the code, check merged PRs that mention `#N`. If fixed, say so, close nothing without Peter, and stop.
- Batch two or three tiny related issues (docs fixes) into one thread. Keep anything needing review rounds separate. One issue per PR.
- Spans more than one session? Plan file per AGENT-GUIDE "Planning multi-session work".

## 2. Branch and build

- Repo may need `add_repo` (push access) this session; don't pre-check with curl. Branch from `main`, pull first.
- The sandbox can't compile. CI is the build check.

## 3. Implement

- Read `docs/SPEC.md` for the area. Decision change means spec, README, AGENTS.md and `docs/TESTING.md` in the same commit.
- TDD at the seams in `docs/TESTING.md`: one failing test, push to a draft PR, confirm CI red for the right reason, then the fix. No test seam possible: add a device checklist step (with `adb` commands) instead.
- Hard rules: no INTERNET permission, no new libraries without asking, no Compose.

## 4. PR

- Merge `main` in first. Run `/simplify` once before marking ready. Delete `.planning/`.
- Open via `gh api repos/spaceklippe/print-to-app/pulls -f title=... -f head=BRANCH -f base=main -f body=...` (`gh pr create` fails). Body starts with the attribution lines from the session context and says `Closes #N`.
- Assign `petervk`, then request review, each separate calls. Docs-only PRs skip CI, so Peter merges them with admin bypass.
- Subscribe to PR activity; poll `commits/BRANCH/check-runs` and fix failures. Required: "Build and policy checks", "Lint", "Unit and Robolectric tests".

## 5. Hand off

Short summary: branch, PR link, CI evidence on the final commit, what was not run on a device, open questions. Then wrap up the thread; next batch gets a new thread. Three failed attempts at one problem: stop and ask Peter.
