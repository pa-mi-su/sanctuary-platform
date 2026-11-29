# Sanctuary learning contract

English-first core learning module. Existing prayer/calendar behavior stays independent.

## Product

First use asks who is learning (family, exploring Catholicism, growing in faith), then whether to begin with the basics or choose a starting level with a short self-assessment. Selection is editable and never deletes progress. Family learning is parent-guided under the existing account; no child names, birthdays, public profiles or leaderboards are collected.

A path contains ordered units and short lessons. A lesson combines reading, sourced explanations and exercises. Daily challenge and flashcard review reuse published exercises. No hearts, purchases or failure lockouts. Explanations remain available after mistakes. Repeating a completed lesson creates another run without losing completion history.

## Content and publishing

Versioned lessons are authored in admin. A draft has audience, unit, position, reading, three to ten multiple-choice questions (including two-option true/false), explanations and HTTPS source references. Publishing requires explicit review confirmation and a reason recorded with the authenticated admin identity. Published revisions are immutable; corrections create a new draft. Publishing a correction supersedes the previous revision; already-scheduled challenges retain that immutable snapshot. Explicitly retiring content prevents new starts but preserves existing run snapshots. Future daily challenges may be withdrawn with an audit reason and replaced before their UTC date; today’s challenge is fixed. No generated bulk content is published automatically.

Initial English starter content is draft-only pending editorial review. This implementation must not be represented as a reviewed year-long curriculum. A full year of five distinct daily questions needs 1,825 reviewed exercises and a separately reviewed curriculum for each audience.

## Durable behavior

PostgreSQL is the source of truth. Authenticated progress is account-scoped; account deletion cascades. Guests can browse and reveal flashcards, while saved progress requires the existing account sign-in. No separate learning identity.

Every run snapshots ordered question IDs from immutable lesson revisions. Answers are graded by the server, persisted before explanation is returned, and first-answer-wins. Duplicate requests return the saved answer. The API owns completion and scoring. Retrying a start with the same request UUID returns the same run. Daily challenge has one run per account per UTC date, selected from a curated published schedule; all clients display the UTC reset time. No device-clock scoring or random per-device daily selections.

Review is scheduled by the server with bounded intervals (1, 3, 7, 14, 30 days). Review writes carry event UUIDs so retries cannot advance a card twice. Again returns the card to the next day. Learning events are serialized per account with database row locks, and independent accounts do not block one another. Published content and scheduled sets are bounded; library endpoints use pagination, not full-table downloads.

## Delivery

Additive Flyway migration; API first; native and web clients tolerate an older API through an unavailable/retry state. Admin publishing and lesson retirement are auditable. No production deployment, mass user mutation or account creation is part of branch implementation. Tests must cover grading, idempotency, concurrent duplicate answers, privacy, publication validation, repeat lessons, date boundaries and review scheduling. Shared sage palette, accessible controls, native Back and scroll behavior apply to all learning screens.
