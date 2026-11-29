# Repeatable novenas and Me cleanup

## Behavior

Completed novenas are no longer listed as a section in Me on iOS, Android, or web. After the final day is saved, a novena becomes eligible to start again. Starting again writes a new start date, Day 1, an empty completed-day list, disabled per-commitment reminder settings, and active status. It does not automatically enroll the user in another cycle. Existing completed records from previous releases are also restartable. Favorite status is unaffected.

No historical account rows are deleted and no score/history feature is introduced. The existing API upsert replaces the single user/novena commitment, including its progress fields, so no schema or API change is required. Completed status remains an internal terminal state until replaced by a new run; it is not a permanent UI lock.

## Corrections

- iOS: remove completed Me section; remove completed-state start prohibitions in the view and progress store. Retain active-run and in-flight mutation guards and failed-save rollback.
- Android: remove completed Me section and disabled completed action; allow both normal and deferred starts after completion; block duplicate active starts. Decrement the active count on final completion and restore it if saving fails.
- Web: remove completed Me section/input/computation. Treat completed progress as ready to start; allow the completed fallback action as well. Publish successful saves immediately to a writable server-backed signal so an old completed response does not hide the newly active cycle. Block duplicate pending saves and show a localized save error. Roll back failed starts/completions and only show completion congratulations after successful persistence. Deferred starts no longer treat completed records as already active. Late mutation callbacks check the authenticated owner before updating account state.

## Validation

- iOS native development build passed. Extended progress regression executable covers legacy completed records, restart at Day 1 with empty checked days, failed-restart rollback/retry, active-run duplicate protection, and another completion/restart cycle, in addition to existing completion rollback/account-isolation tests.
- Android development build and 55 unit tests passed. Repository restart requests were reviewed: all progress fields are replaced by the existing upsert; UI/deferred actions no longer block completed records.
- Web production build and 73 tests passed. Added checks for completed-run Start action, pending duplicate protection, fresh start request fields, failed-save recovery, and final completion followed by a second cycle.
- Shared color contract and native theme checks passed; no theme changes are part of this fix.

Physical-device and authenticated multi-device end-to-end testing were not performed. No production deployment or store release is part of this change.
