#!/usr/bin/env bash
# Fails if a working plan is left in .planning/. Plan files are scratch notes for one branch
# (AGENTS.md, "Planning multi-session work") and must be deleted before a PR is marked ready, so
# GitHub issues, docs/SPEC.md and docs/TESTING.md stay the only lasting record (#117).
#
# CI runs it on ready (non-draft) PRs and on pushes to main, not on drafts.
#
# Usage: scripts/check-no-plan-files.sh [repository root, default .]
set -euo pipefail

root="${1:-.}"
dir="$root/.planning"

if [[ -d "$dir" ]] && [[ -n "$(find "$dir" -type f -print -quit)" ]]; then
  echo "Plan files are still in .planning/:" >&2
  find "$dir" -type f | sed "s|^$root/||" >&2
  echo "Move anything that lasts into SPEC, TESTING or an issue, then delete .planning/ before marking the PR ready." >&2
  exit 1
fi
echo "OK: no plan files in .planning/."
