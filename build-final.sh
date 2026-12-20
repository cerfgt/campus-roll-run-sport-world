#!/usr/bin/env bash
set -euo pipefail

PROJECT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
cd "$PROJECT_DIR"

export LANG=C.UTF-8
export LC_ALL=C.UTF-8
export JAVA_HOME="${JAVA_HOME:-/usr/lib/jvm/java-21-openjdk-amd64}"
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Android/Sdk}"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
export GRADLE_USER_HOME="$PROJECT_DIR/.gradle-home"

# Optional local overrides, deliberately excluded from source archives.
if [[ -f "$PROJECT_DIR/signing.properties" ]]; then
    set -a
    # shellcheck source=/dev/null
    source "$PROJECT_DIR/signing.properties"
    set +a
fi

if (( $# == 0 )); then
    set -- clean assembleDebug testDebugUnitTest lintDebug assembleRelease lintRelease
fi

exec ./gradlew --no-daemon --console=plain \
    ${RELEASE_STORE_FILE:+-PRELEASE_STORE_FILE="$RELEASE_STORE_FILE"} \
    ${RELEASE_STORE_PASSWORD:+-PRELEASE_STORE_PASSWORD="$RELEASE_STORE_PASSWORD"} \
    ${RELEASE_KEY_ALIAS:+-PRELEASE_KEY_ALIAS="$RELEASE_KEY_ALIAS"} \
    ${RELEASE_KEY_PASSWORD:+-PRELEASE_KEY_PASSWORD="$RELEASE_KEY_PASSWORD"} \
    "$@"
