<!--
Working plan for one branch (AGENTS.md, "Planning multi-session work").
Copy to .planning/<issue>-<slug>.md on the feature branch. Delete it before marking the PR ready:
CI fails a ready PR that still has .planning/.
-->
# Plan: #<issue> <issue title>

## Goal

<One sentence: the end state, as the issue describes it. The issue is the source of truth; if
scope changes, change the issue first.>

## Next step

<The single next action. Update it whenever a slice changes state.>

## Slices

One TDD slice per line: the failing test, then just enough code. Tick a slice only once CI shows
it green.

- [ ] <Slice 1: test name, expected failure>
- [ ] <Slice 2>
- [ ] Review pass and refactor
- [ ] Device checklist steps added to docs/TESTING.md (or none needed)

## Errors tried

What failed and what was tried, so the next session doesn't repeat it. After 3 failed attempts at
one problem, stop and ask Peter.

| Problem | Attempt | Result |
| --- | --- | --- |

## Notes

Findings for this branch only. Before the PR is ready, move anything that lasts: decisions to
docs/SPEC.md, device steps to docs/TESTING.md, follow-ups to new issues.
