# Plan: #64 Refresh an open print dialog, then #83 Service-on status

Both issues start with emulator facts. One branch (claude/project-thread-y4a8e7), so the PRs go
one after the other: #64 first, then #83.

## Goal

#64: the print dialog never offers a deleted quick printer and shows adds and renames, as far as
the emulator shows it is stale today. #83: the setup screen says the service is on only when it is.

## Next step

Run `ProbeTest` (temporary, androidTest) on API 35/36 (e2e.yml dispatched on the branch) and on
API 37 (Peter's emulator, Remote Control). Read the "Probe" logcat lines, then design the fixes.

## Slices

- [ ] Probe results recorded below
- [ ] #64 slices (after the probe)
- [ ] #83 slices (after the probe)
- [ ] Delete ProbeTest; review pass; device checklist steps

## Errors tried

| Problem | Attempt | Result |
| --- | --- | --- |

## Notes

- Code at 027eccf: onValidatePrinters already removes ids the store no longer has; discovery start
  and state tracking only add. A job for a deleted id falls back to Print to App (pinnedFor null).
