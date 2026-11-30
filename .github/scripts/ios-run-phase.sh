#!/usr/bin/env bash
# Preserve the original command's exit code, complete logs, and a concise live console.
set -euo pipefail
phase="${1:?phase required}"; shift
[[ "$phase" =~ ^[a-zA-Z0-9_-]+$ && "$#" -gt 0 ]] || { echo 'Invalid iOS phase'; exit 2; }
started="$(date +%s)"
logdir="${RUNNER_TEMP:?RUNNER_TEMP is required}/ios-logs"
mkdir -p "$logdir"
heartbeat() {
  sleeper=''
  trap 'if [[ -n "$sleeper" ]]; then kill "$sleeper" 2>/dev/null || true; fi; exit 0' TERM INT
  while true; do
    sleep 60 & sleeper=$!
    wait "$sleeper" || return
    printf '[%s] %ss elapsed · %s\n' "$phase" "$(($(date +%s)-started))" "$(date -u +%FT%TZ)"
  done
}
heartbeat & pulse=$!
cleanup() { kill "$pulse" 2>/dev/null || true; wait "$pulse" 2>/dev/null || true; }
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM
format_log() {
  if [[ "$1" == xcodebuild ]] && command -v xcbeautify >/dev/null 2>&1; then
    xcbeautify --renderer github-actions
  else
    cat
  fi
}
printf '[%s] Started %s\n' "$phase" "$(date -u +%FT%TZ)"
set +e
"$@" 2>&1 | tee "$logdir/$phase.log" | format_log "$1"
statuses=("${PIPESTATUS[@]}")
set -e
result=0
for status in "${statuses[@]}"; do
  if [[ "$status" -ne 0 && "$result" -eq 0 ]]; then result="$status"; fi
done
elapsed="$(($(date +%s)-started))"
printf '[%s] Finished in %ss · exit %s\n' "$phase" "$elapsed" "$result"
printf '| %s | %ss | %s |\n' "$phase" "$elapsed" "$result" >> "${GITHUB_STEP_SUMMARY:?GITHUB_STEP_SUMMARY is required}"
exit "$result"
