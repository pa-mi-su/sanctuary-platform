# Learn Your Faith: release and validation

## Delivered on the carousel branch

English onboarding offers Children & family, Exploring Catholicism, and Growing in my faith. Each path supports ordered units, reading, sourced exercises, repeat lessons, flashcards, scheduled review and curated daily challenges. The starting-level recommendation is a self-assessment, not a diagnostic placement test. Users can change their path without deleting saved progress.

Native iOS and Android screens use the existing account, sage palette and navigation. Web uses the existing Home overlay. Admin includes draft editing, source references, explicit review/publish, immutable revisions, retirement, daily scheduling and audited future withdrawal. Existing admin authentication and MFA protections apply.

This is the foundation for a learning library, not a completed year-long course. Three starter lessons and fifteen exercises are seeded as **drafts**. No lesson is automatically published. English is the only learning-content language in this release. No separate child account, public leaderboard, hearts, paid lives, XP economy or streak rewards are introduced.

## API contract

- Registered users only: `GET /content/learn/library`, `/lessons/{id}`, `/cards`, `/daily`; all require the existing verified account JWT.
- Signed in: `GET /me/learn/library`, `GET/PUT /me/learn/profile`, `POST /me/learn/runs`, `GET /me/learn/runs/{id}`, `POST /me/learn/runs/{id}/answers/{questionId}`, `GET/POST /me/learn/review`.
- Existing secured admin: `/admin-api/learning/lessons`, lesson save/publish/retire, and `/admin-api/learning/daily` with future withdrawal.

Audience is `family`, `explore` or `deepen`. Content pagination uses bounded keyset cursors. Starts and reviews carry UUID retry keys; answers are first-write-wins. The server owns score, completion, UTC daily boundaries and review dates. Shared examples in `contracts/learning/v1/examples.json` are checked against Java, Swift and Kotlin models. They are test fixtures, not a public content bundle.

## Initial module validation completed locally (2026-11-29)

| Area | Evidence |
| --- | --- |
| API | Full Maven package: 132 tests, zero failures/errors, one skipped; 17 learning tests including real PostgreSQL transactions and HTTP security/contract checks |
| Web | 91 tests passing, including admin conflicts, account switching, retry identity, and actual Home card wiring; production build |
| Android | 56 unit tests; eight emulator UI tests including learning, Back, calendar gestures and sheet appearance; DEV build and UAT/production compilation |
| iOS | DEV, UAT and production simulator builds; iPhone SE (iOS 18.2) and iPhone 18 Pro (iOS 27.2) UI tests traversing all three paths, reading, flashcard reveal and left-edge Back; sixteen shared fixtures decoded using production models |
| Responsive web | Reader and revealed flashcard inspected; document width stayed within 320, 390, 768 and 1440 pixel viewports |
| Workflow isolation | 13 tests, 212 assertions; contract changes select validation without push deployments |
| Appearance | Shared color contract and contrast checks |

Native UI tests use isolated fixtures and test hosts. Backend tests use disposable local PostgreSQL. These checks do not certify every physical phone, a real production load profile, or successful store deployment. Existing production accounts were not changed to generate test progress.

## Safe rollout

1. Apply API migrations V28 and V29 first. They add tables and draft content without changing prayer/calendar records.
2. Check authenticated account isolation and database performance in DEV with the deployed API. Old APIs display an unavailable/retry state in the new clients.
3. Have a qualified content reviewer verify each lesson, explanation, audience suitability and source. Publish through admin only after review. Confirm daily coverage per audience; unpublished dates remain unavailable rather than recycling invented content.
4. Release web and mobile clients after the API is healthy. Verify real sign-in, resume, cross-device progress and scheduled daily reset in DEV/UAT before production promotion.
5. Expand the reviewed curriculum through admin. Keep operational backups, existing authentication protections and normal release monitoring in place. Retiring content blocks new starts while preserving saved runs; corrections use a new immutable revision.

Publication is an editorial action. Shipping the code does not constitute content approval. A year's worth of unique daily challenges needs a substantial separately reviewed question bank; the current starter drafts are not represented as that bank.

## Visual evidence

- [iOS onboarding](qa/ios-onboarding.png)
- [Web phone flashcard](qa/web-phone-flashcard.png)

Screenshots show isolated test content, not approved published content.

## Navigation regression found during extended QA

The compact iOS 18.2 regression run exposed a settings/privacy navigation render loop: the main thread repeatedly rebuilt SwiftUI navigation views, making the app unresponsive to automation. Destination builders captured the parent view containing the dismissal environment. Settings now pops through its parent-owned presentation binding, and destination closures capture only their dependencies. The same forms/settings/privacy one-level Back test then passed in 28 seconds. No screen, gesture threshold or account data was removed to make the test pass. This also addresses an older-OS issue outside the learning screens.

The learning UI test explicitly brings a whole target into view before tapping it; a partially visible Home card can otherwise have its center obscured by bottom navigation. CI now retains simulator test results and screenshots for diagnosis rather than losing failure evidence.


## Illustrated member-only update (2026-11-29)

Learning is now included in the looping Home carousel and an illustrated feature below Patronage/Intentions on iOS, Android and web. Four original paintings support the hero and three paths. The experience includes illustrated onboarding, lesson journeys, paragraph-sized reading, animated feedback and revealable cards. Reduced motion is respected. No published content or completion history was fabricated.

Every learning content/progress route now requires sign-in. The existing account flow returns users to learning after authentication. New reading progress is server-validated and monotonic. Admin has a read-only progress dashboard, bounded account search and cursor pagination for attempts, individual saved answers, reading records and spaced-review schedules. Individual account inspection is audited. See `learning-contract.md` for metric definitions and `artwork.json` for original prompts and matching asset hashes.

Deployment order: apply API migrations **V30 and V31** before deploying these clients. No new database extension is required. Admin account search uses indexed name/email prefixes. Older guest learning requests will be rejected by design; normal public prayer/calendar access is unchanged. Draft content still needs explicit editorial review and publication in admin.

Latest local checks:

- API: 133 tests, no failures/errors, one existing skipped test; PostgreSQL migrations, authenticated HTTP boundaries, cross-account isolation, unique completions versus attempts, reading page bounds/monotonicity and escaped indexed account searches.
- Web: production build and 97 passing tests. Includes guest gating, authenticated reading writes, retry identities, account changes, protected admin reports, carousel looping and vertical/horizontal gesture discrimination. Existing bundle-size and qrcode warnings remain; no budget was loosened.
- Android: 56 unit tests and eight emulator interaction tests pass on Android 15, including learning and existing calendar/Back/sheet regressions.
- iOS: the full three-path reading/flashcard/edge-Back journey passes on iPhone 18 Pro (iOS 27.2). The same journey, including the normal fixture sign-in flow, also passes on iPhone SE (3rd generation, iOS 18.2).
- Browser visual check of actual components with isolated shared fixtures at 320, 390, 768 and 1440 CSS pixels: no horizontal overflow; original artwork loaded, reading controls remained contained, path cards stacked on phones and used columns on desktop. Fixture previews are not a claim that draft lessons are publicly published.
- Shared palette, native identity assets, byte-identical learning artwork and 13 workflow-targeting checks (212 assertions) pass. CI now enforces learning artwork parity, and the isolated iOS learning test app is ad-hoc signed so normal Keychain login can be exercised.

These checks cover the named simulators/emulator and responsive widths, not every physical device or OS version.
