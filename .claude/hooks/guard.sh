#!/usr/bin/env bash
set -euo pipefail

INPUT="$(cat)"

TOOL_NAME="$(echo "$INPUT" | jq -r '.tool_name // empty')"
FILE_PATH="$(echo "$INPUT" | jq -r '.tool_input.file_path // empty')"
COMMAND="$(echo "$INPUT" | jq -r '.tool_input.command // empty')"

PROTECTED_FILE_REGEX='(^|/)(\.env(\..*)?|local\.properties|secrets\.properties|keystore\.properties|google-services\.json|GoogleService-Info\.plist|.*\.(jks|keystore|p12))$'

block() {
  echo "Blocked by Claude project guard: $1" >&2
  exit 2
}

if [[ "$TOOL_NAME" =~ ^(Edit|Write|MultiEdit)$ ]]; then
  if [[ "$FILE_PATH" =~ $PROTECTED_FILE_REGEX ]]; then
    block "attempt to edit protected file: $FILE_PATH"
  fi
fi

if [[ "$TOOL_NAME" == "Bash" ]]; then
  if [[ "$COMMAND" =~ git[[:space:]]+push ]]; then
    block "git push is not allowed"
  fi

  if [[ "$COMMAND" =~ git[[:space:]]+reset[[:space:]]+--hard ]]; then
    block "git reset --hard is not allowed"
  fi

  if [[ "$COMMAND" =~ git[[:space:]]+clean ]]; then
    block "git clean is not allowed"
  fi

  if [[ "$COMMAND" =~ rm[[:space:]]+-rf ]]; then
    block "rm -rf is not allowed"
  fi

  if [[ "$COMMAND" =~ (^|[[:space:]])(curl|wget)[[:space:]] ]]; then
    block "curl/wget are blocked; use WebFetch with allowed domains instead"
  fi

  if [[ "$COMMAND" =~ \./gradlew[[:space:]].*(publish|upload|signingReport) ]]; then
    block "publishing/uploading/signingReport Gradle tasks are blocked"
  fi

  if [[ "$COMMAND" =~ (^|[[:space:]])(cat|grep|awk|sed|less|more|head|tail)[[:space:]].*(\.env|local\.properties|secrets\.properties|keystore\.properties|google-services\.json|GoogleService-Info\.plist|\.jks|\.keystore|\.p12) ]]; then
    block "attempt to read protected secret/config file through shell"
  fi
fi

exit 0