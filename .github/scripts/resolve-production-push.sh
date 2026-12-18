#!/usr/bin/env bash
# Sourced by the production deploy after reading PRE_DEPLOY_TASK_DEFINITION.
# This reads only secret references; it never retrieves Firebase credentials.
resolve_production_push() {
  local current_push current_secret
  current_push="$(jq -er '
    [.containerDefinitions[] | select(.name == "Main")] |
    if length != 1 then error("Expected exactly one Main container") else .[0] end |
    [.environment[]? | select(.name == "SANCTUARY_PUSH_ENABLED") | .value] |
    if length > 1 then error("Duplicate push settings") else .[0] // "false" end
  ' "$1")" || return 1
  current_secret="$(jq -er '
    [.containerDefinitions[] | select(.name == "Main") | .secrets[]? |
      select(.name == "SANCTUARY_FIREBASE_SERVICE_ACCOUNT_JSON") | .valueFrom] |
    if length > 1 then error("Duplicate Firebase references") else .[0] // "" end
  ' "$1")" || return 1
  SANCTUARY_PUSH_ENABLED="${SANCTUARY_PUSH_ENABLED:-${current_push}}"
  FIREBASE_SECRET_ARN="${FIREBASE_SECRET_ARN:-${current_secret}}"
  if [[ "$SANCTUARY_PUSH_ENABLED" != true && "$SANCTUARY_PUSH_ENABLED" != false ]]; then
    echo '::error::Production push enabled must be true or false.' >&2
    return 1
  fi
  if [[ "$SANCTUARY_PUSH_ENABLED" == true && "$FIREBASE_SECRET_ARN" != arn:aws:secretsmanager:*:secret:* ]]; then
    echo '::error::Enabled production push requires an existing Firebase secret reference; deployment stopped.' >&2
    return 1
  fi
}
resolve_production_push "$@"
