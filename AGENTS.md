# Sanctuary development instructions

## Project and sources of truth

Sanctuary is one platform with a Java/Spring API (`apps/api`), Angular web client
(`apps/web`), SwiftUI iOS client (`apps/ios`), and Kotlin/Compose Android client
(`apps/android`). The API owns PostgreSQL access and shared account/content state.
Clients use the API, not database or infrastructure credentials.

Read the relevant source and `.github/workflows/` before changing build or release
behavior. Platform READMEs explain architecture, but some CI descriptions are older
than the workflows. Use `contracts/learning/v1/examples.json` and
`docs/learning/learning-contract.md` for learning behavior; verify the implementation
when documentation and code disagree.

## Working agreements

- Preserve the user's task scope and existing authorization. Complete authorized
  edits, diagnosis and verification without repeated permission questions.
- Inspect branch and working-tree state first. Follow a requested branch; otherwise
  use a `codex/` feature branch based on current `origin/dev`. Preserve unrelated
  local edits and untracked files. Never fold generated local metadata into a change
  merely to make `git status` clean.
- Keep independent tasks isolated. Two agents should not concurrently edit the same
  files or switch a shared checkout's branch. Delegate when requested or justified by
  applicable instructions, with clear file ownership.
- Make the smallest supported change. For investigations, establish the failing
  boundary from logs/reproduction before changing configuration; distinguish facts,
  hypotheses and confirmed causes. Preserve the original failing evidence.
- Test the changed behavior at the appropriate level. Do not weaken assertions,
  skip failing coverage or relax a deadline just to obtain a green result. Set
  deadlines from measured cold-build, startup, execution and cleanup costs.
- Keep credentials, signing material, tokens and personal data out of instructions,
  commits, screenshots and reports. Use existing authorized authentication paths.

## Checks to select by change

Run commands from the repository root unless shown otherwise. Install dependencies
only when needed, respecting the checked-in lockfiles and wrappers. These are a
menu, not a requirement to rebuild every platform for every edit.

| Area | Command / prerequisite |
| --- | --- |
| API | Java 21; `(cd apps/api && mvn -q test)` |
| API database integration | Use isolated local PostgreSQL 17 and the test credentials/config in `.github/workflows/api-dev-deploy.yml`; set `ADMIN_TEST_DB_URL` to its localhost JDBC URL and `SANCTUARY_PUSH_ENABLED=false` before Maven. Report skipped DB tests if no database is available. Never point integration tests at shared DEV or production. |
| Web tests | `npm test --workspace web -- --watch=false` |
| Web build | `npm run build --workspace web` |
| Android unit tests | `(cd apps/android && ./gradlew testDevDebugUnitTest)`; CI uses JDK 21 |
| Android native UI | Use DevDebug and the emulator/instrumentation commands in `.github/workflows/android-pipeline.yml`; compilation alone is not an interaction test. |
| iOS learning recovery | `bash scripts/verify-ios-learning-recovery.sh` (macOS/Xcode) |
| iOS pipeline helpers | `PYTHONDONTWRITEBYTECODE=1 python3 .github/scripts/test-ios-pipeline.py` |
| Workflow isolation | `ruby .github/scripts/test-workflow-path-isolation.rb` |
| DEV lifecycle helper | `bash .github/scripts/test-dev-environment-control.sh` |
| Shared appearance | Run the relevant `scripts/verify-color-contract.py`, `scripts/verify-mobile-theme.py`, and `scripts/verify-learning-artwork.py` with Python 3. |

For iOS native UI, use the generated temporary QA project and the one
`build-for-testing` / `test-without-building` sequence in `ios-pipeline.yml`.
The checked-in project does not itself contain that generated XCTest target.
The current CI baseline pins Xcode 26.3 and iOS 18.6. Do not silently select the
newest installed runtime or change the developer's global Xcode selection. Treat
a toolchain/runtime upgrade as an explicit, measured change; local toolchains may
legitimately differ. Preserve the full required journeys for final validation.

## Environment and release boundaries

- Check the effective API URL, bundle/application ID and workflow target before
  launching a client or mutating an environment. The iOS/Android UAT variants
  currently use the production API; their names do not make them safe DEV fixtures.
- A request to test or create a PR is not by itself a request to deploy, upload to a
  store, publish a draft, choose testers, or promote production. Carry out stages
  already authorized in the conversation; clarify only a material unresolved scope.
- Inspect downstream jobs before a merge, manual dispatch or rerun. Mobile DEV
  workflows can upload to stores; API/web dispatches can deploy. A rerun may execute
  dependent jobs, not just repeat a harmless check.
- Use `dev-environment-control.yml` for requested DEV start/stop actions. Database
  availability, ECS task state and HTTP health are separate observations. Read
  targets/account/region from the workflow and verify account identity for direct
  AWS operations. Do not wake or stop an environment merely for a status report.
- A completed build, accepted upload, processed build, draft track release, tester
  availability and public release are different states. Verify the requested state
  and report any remaining processing or publishing step.

## Repository skills and evidence

- Use `$sanctuary-debug` for application bugs, failed tests, CI stalls and unhealthy
  DEV services: `.agents/skills/sanctuary-debug/SKILL.md`.
- Use `$sanctuary-release` for readiness reviews, builds/uploads, environment
  lifecycle requests and release-status checks:
  `.agents/skills/sanctuary-release/SKILL.md`.
- These are repository skills for the Codex app and CLI. Use available tools or
  authenticated CLIs; neither skill depends on an app-only connector.
- Report the exact commit/run attempt, environment, actual tests and skips, and
  material limits. Separate hosted-runner queue time from execution time. A fixture
  test is not a live DEV check; simulator success does not certify physical push
  delivery. A single passing run does not prove every intermittent platform issue
  is permanently resolved.
