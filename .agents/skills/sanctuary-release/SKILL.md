---
name: sanctuary-release
description: Verify Sanctuary release readiness, inspect build/store availability, and carry out requested builds, uploads, deployments or DEV environment start/stop operations. Distinguish artifacts, uploads, drafts and tester availability; do not use for ordinary feature coding or unexplained test failures alone.
---

# Sanctuary release and environment verification

Follow [AGENTS.md](../../../AGENTS.md) from the repository root. This skill is usable
in the Codex app and CLI through available connectors or authenticated `git`, `gh`,
AWS and platform tooling; do not assume an app-only integration is installed.

## Resolve the requested outcome

Determine the target environment, exact source revision and requested stage:
readiness review, build, upload, tester distribution, backend deployment or public
release. Preserve authorization already given in the conversation. A status request
requires inspection, not a new dispatch. Do not infer public/store promotion from
an upload or merge request. Ask only when a consequential target or stage remains
unclear after inspecting the available context.

Read the current workflow's triggers, path filters, inputs, environment, `if`,
`needs` and downstream jobs before taking action. In particular, dispatching or
rerunning validation can also execute an upload/deploy job. Check for a newer
revision or an existing accepted build before creating duplicate work.

## Current routing to verify against the workflow

| Platform | DEV | UAT | Production |
| --- | --- | --- | --- |
| API | `api-dev-deploy.yml`, `dev` push or dispatch | Inspect actual configuration; do not assume a separate backend exists | `api-prod-deploy.yml`, `main` push or dispatch |
| Web | `web-dev-deploy.yml`, `dev` push or dispatch | Inspect actual configuration | `web-prod-deploy.yml`, `main` push or dispatch |
| iOS | `ios-pipeline.yml`, `Sanctuary-Dev`, `dev` / manual target `dev`, TestFlight upload | `Sanctuary-UAT`, `uat` / target `uat`, TestFlight upload | `Sanctuary-Prod`, `main` / target `prod`, App Store Connect upload |
| Android | `android-pipeline.yml`, `dev`, Play `internal` draft | `uat`, Play `alpha` draft | `main`, Play `production` draft |

The iOS/Android UAT clients currently point at `https://api.mydailysanctuary.com`.
Their DEV variants point at `https://dev-api.mydailysanctuary.com`. Inspect current
platform configuration before launching anything; compiling a UAT variant is not
permission to run exploratory tests against production. Read package/bundle IDs
from the flavor/scheme rather than inferring them from a display name.

## Readiness and verification

Select checks from AGENTS.md according to the change. Treat backend DTOs, Flyway
migrations and all affected clients as a shared contract. Verify backend migration
and health readiness before releasing dependent clients. Database integration tests
use isolated local PostgreSQL; do not run test migrations against shared data.

For native interaction changes, require the relevant real simulator/emulator
journeys, not compilation alone. Keep required cases and assertions. Read the iOS
workflow for its generated QA target, pinned toolchain/runtime and fresh test
manifest; check the actual runtime in XCTest results. Workflow changes need the
pipeline-helper and workflow-isolation checks, not a guessed replacement command.

For learning releases, consult [the contract](../../../docs/learning/learning-contract.md)
and [validation evidence](../../../docs/learning/release-and-validation.md). Verify
current publication and daily coverage by UTC date when relevant; do not reuse a
historical sign-off as proof of today's content. Live verification scripts may
create accounts or change state: inspect their modes and cleanup first, and stay
inside the requested testing/publication scope.

Inspect full run/job conclusions and annotations. A top-level green workflow does
not prove a particular job executed; a skipped upload creates no store build.
Distinguish PR checks from post-merge jobs and separate runner queue time from job
execution. Keep the source SHA, run attempt and environment attached to results.
For a failure requiring diagnosis, use the repository's Sanctuary debugging skill;
if skill selection is unavailable, read its SKILL.md directly.

## Build and distribution evidence

Use the workflow's version-code/build-number resolver. Do not guess the next number
or manually edit version/signing settings just to retry an upload. Confirm each
requested stage from its own evidence:

| State | Evidence needed |
| --- | --- |
| Built | Correct variant/commit plus successful build and resulting artifact |
| Uploaded to Apple | Successful upload response for the correct bundle, version and build number |
| Available in TestFlight | Apple processing state and required tester/group availability; accepted upload alone is insufficient |
| Uploaded to Google Play | Correct package/version code and successfully committed Play edit |
| Available to Play testers | Correct track, release status and rollout/tester availability; `draft` is not distributed |
| Publicly released | Actual production store/release state, within the user's explicit requested scope |

Use existing authenticated services to verify processing/distribution when available.
Otherwise report the accepted upload and identify processing/tester availability as
unverified. Never turn an Android draft into a published release solely because a
user asked whether a build exists. iOS upload does not itself select TestFlight
testers or submit an App Store version for review. Refer to the
[iOS store checklist](../../../docs/deployment/ios-app-store-verification-checklist.md)
when that stage is requested, checking it against the current workflow.

A retry needs a specific transient reason and authorization for every downstream
stage it can repeat. For a clear allocation/network failure, one authorized retry
is reasonable; inspect its actual result. If the same failure recurs, stop unchanged
retries and report the evidence/blocker. Never use an automation to watch a single
run; if asked to follow it through, monitor in the current task.

## DEV lifecycle operations

For a requested DEV start/stop, inspect
`.github/workflows/dev-environment-control.yml` and
`.github/scripts/dev-environment-control.sh`. Dispatch only the requested action:

```bash
gh workflow run dev-environment-control.yml --repo pa-mi-su/sanctuary-platform --ref dev -f action=status
```

Replace `status` with `start` or `stop` only when that action is requested/authorized.
The start helper waits for RDS, then scales ECS, then verifies HTTP health; let it
perform that sequence rather than racing it with a second lifecycle operation.
For direct AWS inspection, verify `aws sts get-caller-identity` against the workflow's
account before using its region, RDS instance, cluster and service identifiers.

After start, verify database availability, ECS desired/running/pending counts, final
workflow outcome and `https://dev-api.mydailysanctuary.com/health`. HTTP 200 alone
is not a full database/content test. Respect an intentionally suspended environment;
do not wake it merely to answer a status question. Keep production out of a DEV
lifecycle request.

Finish with the actual source/environment, executed versus skipped checks, version
and build identifiers, store/deploy state, and remaining processing or publishing
steps. A concise factual status is preferable to a generic claim that everything
is released.
