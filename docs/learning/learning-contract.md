# Sanctuary learning contract

English-first core learning module. Existing prayer/calendar behavior stays independent.

## Product

First use asks who is learning (family, exploring Catholicism, growing in faith), then whether to begin with the basics or choose a starting level with a short self-assessment. Selection is editable and never deletes progress. Family learning is parent-guided under the existing account; no child names, birthdays, public profiles or leaderboards are collected.

A path contains ordered units and short lessons. A lesson combines reading, sourced explanations and exercises. Daily challenge and flashcard review reuse published exercises. No hearts, purchases or failure lockouts. Explanations remain available after mistakes. Repeating a completed lesson creates another run without losing completion history.

## Content and publishing

Versioned lessons are authored in admin. A draft has audience, unit, position, reading, three to ten multiple-choice questions (including two-option true/false), explanations and HTTPS source references. Publishing requires explicit review confirmation and a reason recorded with the authenticated admin identity. Published revisions are immutable; corrections create a new draft. Publishing a correction supersedes the previous revision; already-scheduled challenges retain that immutable snapshot. Explicitly retiring content prevents new starts but preserves existing run snapshots. Future daily challenges may be withdrawn with an audit reason and replaced before their UTC date; today’s challenge is fixed. No generated bulk content is published automatically.

Initial English starter content is draft-only pending editorial review. This implementation must not be represented as a reviewed year-long curriculum. A full year of five distinct daily questions needs 1,825 reviewed exercises and a separately reviewed curriculum for each audience.

## Durable behavior

PostgreSQL is the source of truth. Authenticated progress is account-scoped; account deletion cascades. Learn Your Faith is registered-user-only. Guests see an illustrated introduction and the existing sign-in/create-account flow. Every learning content endpoint and progress endpoint requires a verified account JWT; direct URLs do not bypass this boundary. No separate learning identity.

Every run snapshots ordered question IDs from immutable lesson revisions. Answers are graded by the server, persisted before explanation is returned, and first-answer-wins. Duplicate requests return the saved answer. The API owns completion and scoring. Retrying a start with the same request UUID returns the same run. Daily challenge has one run per account per UTC date, selected from a curated published schedule; all clients display the UTC reset time. No device-clock scoring or random per-device daily selections.

Review is scheduled by the server with bounded intervals (1, 3, 7, 14, 30 days). Review writes carry event UUIDs so retries cannot advance a card twice. Again returns the card to the next day. Learning events are serialized per account with database row locks, and independent accounts do not block one another. Published content and scheduled sets are bounded; library endpoints use pagination, not full-table downloads.

## Delivery

Additive Flyway migration; API first; native and web clients tolerate an older API through an unavailable/retry state. Admin publishing and lesson retirement are auditable. No production deployment, mass user mutation or account creation is part of branch implementation. Tests must cover grading, idempotency, concurrent duplicate answers, privacy, publication validation, repeat lessons, date boundaries and review scheduling. Shared sage palette, accessible controls, native Back and scroll behavior apply to all learning screens.

## Illustrated experience and reading

Home exposes learning in its looping seven-second carousel and a full-width illustrated feature below Patronage and Intentions. Original shared JPEG assets are identical across iOS, Android and web; provenance is in `artwork.json`. Three illustrated path choices lead to level selection, an ordered lesson journey, paragraph-sized reading pages, server-graded practice and revealable flashcards. Existing published readings are split at blank paragraphs; no generated filler or fake completion state is inserted. Empty paths remain explicitly unpublished, with no pretend daily challenge.

Reading page visits are saved through `POST /me/learn/reading` with `lessonId` and zero-based `step`. The server validates the published lesson and paragraph bounds. One account/lesson row records first/last view and the highest page viewed, monotonically. This is a viewing record, not a claim of comprehension, dwell time or mastery. Account deletion cascades. Run grading, idempotency and review scheduling remain independent of reading state. Failed page saves can be retried without inflating totals.

Transitions respect system reduced-motion preferences. Layouts use available width, flexible wrapping, bounded artwork and minimum touch targets; desktop paths use columns and small phones stack them. Back returns one learning screen. Existing account forms and bottom navigation remain shared.

## Admin learning reports

The Learning library has Content and Learner progress views. Reports use the existing MFA-protected admin cookie boundary and admin request header; an ordinary member cannot read another account’s records. Individual learner detail views are written to `admin_content_audit`. Reports are read-only and never offer score editing or progress deletion.

`/admin-api/learning/progress/overview` reports 30-day active accounts, lesson starts, completed attempts, daily completions, server-graded answers/accuracy, review events and current published lessons, plus 28 UTC days of recorded activity and the eight lowest-accuracy questions. Completed-at determines the completion window, even when a run began earlier. Repeated attempts count separately in aggregate completion totals. Reading activity uses each lesson’s most recent visit; it is not an exhaustive reading-event history.

`/learners` searches name/email prefixes using indexed expressions, with escaped wildcard characters and a 100-character bound. Per-account summaries distinguish unique lesson slugs completed from attempts, daily attempts/completions, answers/correct answers, accuracy, saved/due cards, review events, reading lessons and last recorded learning activity. No time-spent or unobserved engagement metrics are invented.

`/learners/{id}/attempts`, `/reading`, and `/reviews` provide cursor-paginated records; `/attempts/{run}` supplies the immutable prompts and saved answers/explanations for that account’s run. Cursor and ownership checks apply. Pages default to 20/30 records and cap at 50. The dashboard does not download every account or every attempt at once. Query indexes cover recent activity and per-card review history. Identity remains the existing Sanctuary account; there are no child identities or unrelated device/location analytics.
