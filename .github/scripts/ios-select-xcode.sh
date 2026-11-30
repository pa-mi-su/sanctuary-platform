#!/usr/bin/env bash
# One reviewed toolchain for validation and releases; never silently select a new SDK.
set -euo pipefail
version="${IOS_XCODE_VERSION:?IOS_XCODE_VERSION is required}"
[[ "$version" =~ ^[0-9]+\.[0-9]+(\.[0-9]+)?$ ]] || { echo '::error::Invalid Xcode version'; exit 1; }
app="/Applications/Xcode_${version}.app"
[[ -d "$app/Contents/Developer" ]] || { echo "::error::Required Xcode ${version} is not installed on this runner."; exit 1; }
sudo xcode-select -s "$app"
export DEVELOPER_DIR="$app/Contents/Developer"
printf 'DEVELOPER_DIR=%s\n' "$DEVELOPER_DIR" >> "$GITHUB_ENV"
xcodebuild -version
key="$(xcodebuild -version | tr '\n ' '--' | tr -cd '[:alnum:]._+-')"
printf 'cache-key=%s\n' "$key" >> "$GITHUB_OUTPUT"
{
  echo '### iOS toolchain'
  printf 'Xcode %s · host %s · simulator SDK %s\n' "$version" "$(uname -m)" "$(xcrun --sdk iphonesimulator --show-sdk-version)"
} >> "$GITHUB_STEP_SUMMARY"
