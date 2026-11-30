# iOS pipeline audit — November 29, 2026

## Problem and evidence

DEV release `33667e5d` ran simulator validation again after the same checks had passed on its PR. Android validates PRs, then starts its signed release directly after merge. iOS instead waited for a generic simulator build, a separately built navigation test app, another learning test invocation, and finally the device archive.

In iOS run 46321793405 attempt 1, the generic simulator build took about 8 minutes (23:13–23:21 UTC), and the navigation test step about 25 minutes (23:21–23:45 UTC), including simulator startup. The two navigation test methods themselves took about 280 and 285 seconds. The tests eventually passed; the run was canceled while live GitHub status was delayed. That cancellation was premature and added a rerun. No evidence identified Apple's upload service as the cause of those simulator delays.

## Changes

- Validate on PRs and manual runs. Branch pushes to DEV/UAT/main go directly to the matching signed release, following Android's release flow. Manual releases still require successful validation.
- Use standard Apple Silicon `macos-15` runners instead of Intel emulation hosts. Pin Xcode 26.3 for validation and all three release environments; fail clearly if unavailable rather than silently changing SDKs.
- Compile the navigation and learning suites together once with `build-for-testing`; execute that same product with `test-without-building`. The isolated test app keeps real account data untouched. Target-specific Debug configurations remain validated.
- Cache the actual UI-test build directory. Generate stable QA project identifiers so unchanged generated projects can reuse compilation products. Retain SDK, architecture and configuration separation in cache keys. Save a successful compilation even when later UI assertions fail; failed builds and canceled runs cannot populate that cache.
- Explicitly boot an available iPhone on the newest installed runtime supported by the selected SDK. Avoid selecting an incompatible newer runtime or unnecessarily large simulator.
- Stabilize learning UI automation by resolving scroll containers dynamically during transitions and handling the optional system save-password prompt throughout fixture sign-in/onboarding, including presentation during a readiness query; wait for hittability rather than failing on a single transient snapshot. Neither change bypasses learning assertions or changes production sign-in behavior. Start vertical test drags below the horizontal Home carousel; compare settled calendar cell identifiers as well as the header after every arrow/swipe (the week header only names its month). Read calendar identifiers in one accessibility snapshot instead of one remote call per cell.
- Bound simulator boot, build, test and release time. Compiler failures are reported without blindly recompiling three times. Keep full logs and test results as artifacts, with concise console output and a one-minute elapsed-time heartbeat.
- Separate PR concurrency from releases. Serialize releases per environment without canceling a signing/upload job when another run arrives.
- Bound and retry read-only App Store Connect lookups. Preserve existing signing/profile isolation, authenticated upload, and secret cleanup.

## What is intentionally still platform-specific

An Apple device archive, provisioning, signing, IPA export and App Store Connect processing remain necessary. Android and iOS now share the PR-validation/merge-release model; their durations cannot be guaranteed identical. An elapsed-time heartbeat reports that a command remains running, not that Apple has made progress. Test timeouts fail visibly and preserve diagnostics; they do not turn failed tests into successes.

## Validation

Local routing tests exercise every release environment, PR isolation, cancellation and failed/skipped manual validation. Shell scripts are syntax checked. Executable log-wrapper tests verify that a formatter cannot hide a failed build and that heartbeat cleanup does not delay completion. Simulator selection tests cover unavailable and unsupported runtimes, version normalization, and device choice. Existing workflow path/signing isolation tests remain required.

Hosted PR validation is the final check of the pinned GitHub runner image. A successful upload receipt must be checked separately from Apple's subsequent TestFlight processing. Deployment after merge is not authorized merely by opening this PR.

Runner references: [GitHub runner labels](https://github.com/actions/runner-images/blob/main/README.md), [macOS 15 ARM image and installed Xcode versions](https://github.com/actions/runner-images/blob/main/images/macos/macos-15-arm64-Readme.md).

Local combined UI verification passed on iPhone 18 Pro / iOS 27.2: all three test methods (navigation Back, calendar gestures, and all three learning audiences) ran from the single build in 227 seconds. Initial clean combined build: 21 seconds; incremental test-only rebuild: 8 seconds. These are local measurements, not a promise of hosted durations.

The preceding DEV release, still using the old workflow, subsequently completed successfully: App Store Connect accepted build 217 at 00:26:19 UTC on November 30. Its signing/archive/export/upload step started at 00:21:13 UTC (about five minutes). This confirms that the earlier long wait was mostly validation, not the upload itself. Android DEV build 343 had already uploaded successfully.
