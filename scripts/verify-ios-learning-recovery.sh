#!/bin/bash
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
qa_dir="$(mktemp -d /tmp/sanctuary-learning-recovery.XXXXXX)"
trap 'rm -rf "$qa_dir"' EXIT
xcrun swiftc -module-cache-path "$qa_dir/modules" \
  "$root/apps/ios/Sanctuary/Core/Domain/Learning.swift" \
  "$root/apps/ios/Sanctuary/Core/Application/LearningStore.swift" \
  "$root/apps/ios/Scripts/verify-learning-recovery.swift" -o "$qa_dir/check"
"$qa_dir/check"
