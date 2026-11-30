# Novena completion, reset and progress parity

Implementation on `codex/next-feature-fix`, based on `8117cfec`.

## Shared acceptance behavior

1. A signed-in novena detail displays completed days / total days and a progress bar.
2. Marking the current day updates progress. The final day is saved as completed
   before congratulations appears; failed persistence must not congratulate.
3. Congratulations requires an explicit Done action. Done deletes only the current
   user's commitment for this novena. Duplicate taps cannot overlap reset/start.
4. Reset failure leaves the completed cycle available for retry with an error.
5. Successful reset clears all completed days, selects day 1, and permits Start.
6. A new cycle starts active at day 1 with no completed days. Previously locked
   completed records can also be removed via Stop Novena.
7. Me has no completed-novenas section. Independent account reminder definitions,
   favorites, Firebase settings and other novenas are not deleted by reset.
8. Progress animation respects iOS Reduce Motion, Android system animator duration
   scale and web prefers-reduced-motion.

## Evidence and limits

| Check | Web | iOS | Android |
| --- | --- | --- | --- |
| Final completion, reset retry, duplicate reset, fresh cycle | App facade regression uses controlled responses, including stale server-list state | Executable real-store regression with controlled repository, including failed final save/reset | Source traced through ViewModel/repository; native UI journey not executed |
| Progress and completed Stop control | Component tests for 100%, 0% and saving-disabled controls | SwiftUI simulator build | Compose/test-source compilation |
| Existing regression suite | 73 web tests passed | Store harness passed | 55 unit tests passed |
| Interactive motion, dialogs and Me removal | Not browser-automated | Not simulator-interaction tested | No connected test device; not emulator-interaction tested |

The native builds are compilation evidence, not full UI parity certification.
No live DEV account or production data was used. No deployment was performed.

The API contract is unchanged: `PUT /me/novena-commitments/{id}` saves the current
cycle, and `DELETE /me/novena-commitments/{id}` removes that user's cycle regardless
of active/completed status. There is no schema migration and no permanent cycle
history introduced. Cross-device simultaneous mutation semantics remain those of
the existing API; these client tests do not establish cross-device serialization.

Before release, execute the numbered journey with real controls on web, an iOS DEV
simulator and an Android DEV emulator against isolated fixtures, including failed
final save, failed Done, relaunch after reset, an existing completed record and
reduced-motion settings. Check the removed Me section in each signed-in client.
