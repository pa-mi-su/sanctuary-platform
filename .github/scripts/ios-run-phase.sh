#!/bin/bash
# Stream unfiltered diagnostics, report elapsed time, and preserve the command exit status.
set -euo pipefail
phase_name="${1:?Pass a phase name}"; shift
phase_started=$(date +%s)
phase_log="${RUNNER_TEMP:?}/ios-${phase_name}.log"
heartbeat_pid=''
cleanup() {
  if [[ -n "$heartbeat_pid" ]]; then kill "$heartbeat_pid" 2>/dev/null || true; wait "$heartbeat_pid" 2>/dev/null || true; fi
}
trap cleanup EXIT
(
  heartbeat_timer=''
  trap 'if [[ -n "$heartbeat_timer" ]]; then kill "$heartbeat_timer" 2>/dev/null || true; fi; exit 0' TERM INT
  while true; do
    sleep 30 >/dev/null 2>&1 &
    heartbeat_timer=$!
    wait "$heartbeat_timer" || exit 0
    heartbeat_timer=''
    printf '[%s] still running: %ss elapsed\n' "$phase_name" "$(( $(date +%s) - phase_started ))"
  done
) &
heartbeat_pid=$!
printf '[%s] started\n' "$phase_name"
set +e
NSUnbufferedIO=YES "$@" 2>&1 | tee "$phase_log"
phase_codes=("${PIPESTATUS[@]}")
set -e
phase_status=${phase_codes[0]}
if [[ "$phase_status" == 0 ]]; then phase_status=${phase_codes[1]}; fi
phase_elapsed=$(( $(date +%s) - phase_started ))
printf '[%s] finished in %ss, exit %s\n' "$phase_name" "$phase_elapsed" "$phase_status"
if [[ -n "${GITHUB_STEP_SUMMARY:-}" ]]; then
  printf '| %s | %ss | %s |\n' "$phase_name" "$phase_elapsed" "$phase_status" >> "$GITHUB_STEP_SUMMARY"
fi
exit "$phase_status"
