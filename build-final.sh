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

# NETLAYER_KEY5 (protocol signing salt) is never stored in this repository.
# Inject it at build time via the environment: the value is passed to Gradle as
# -PNETLAYER_KEY5 and compiled into BuildConfig.NETLAYER_KEY5.
# If nothing is injected, BuildConfig.NETLAYER_KEY5 stays empty and SaltProvider
# falls back to the placeholder FIXED_SALT, so every authenticated request gets a
# wrong tokenSign and is rejected by the server.
# NETLAYER_KEY5_FILE may point to a one-line file holding the salt (used only
# when NETLAYER_KEY5 itself is unset).
if [[ -z "${NETLAYER_KEY5:-}" && -n "${NETLAYER_KEY5_FILE:-}" && -f "$NETLAYER_KEY5_FILE" ]]; then
    NETLAYER_KEY5="$(head -n1 "$NETLAYER_KEY5_FILE" | tr -d '\r\n')"
fi

if (( $# == 0 )); then
    set -- clean assembleDebug testDebugUnitTest lintDebug assembleRelease lintRelease
fi

# --- optional runtime shim dex packaging (SHIM_DIR) --------------------------
# SHIM_DIR may point to a directory holding the three runtime shim dexes
# (classes2_kotlin.dex / classes3_uosplit.dex / classes4_awindow.dex).
# They are appended AFTER the app's own classes*.dex using a DYNAMIC index
# (max existing + 1) and the APK is re-aligned / re-signed with the same key.
# Dynamic numbering matters: ART enumerates classes.dex, classes2.dex, ... and
# STOPS at the first missing index, so a hard-coded classes10/11/12 silently
# drops the shim on a release build that only ships one classes.dex.
SHIM_SRC_FILES=(classes2_kotlin.dex classes3_uosplit.dex classes4_awindow.dex)

dex_indices () { # apk -> newline-separated numeric dex indices (classes.dex == 1)
    local e i
    while IFS= read -r e; do
        case "$e" in
            classes.dex) echo 1 ;;
            classes*.dex)
                i="${e#classes}"; i="${i%.dex}"
                case "$i" in ''|*[!0-9]*) ;; *) echo "$i" ;; esac ;;
        esac
    done < <(unzip -Z1 "$1" 2>/dev/null)
}

inject_shim () { # apk
    local apk="$1" w maxidx=0 idx distinct n1 n2 n3 f bt omax=0 odist
    local -a existing=() oidx=()
    [[ -n "${SHIM_DIR:-}" ]] || return 0
    for f in "${SHIM_SRC_FILES[@]}"; do
        [[ -f "$SHIM_DIR/$f" ]] || { echo "[FATAL] SHIM_DIR lacks $f" >&2; exit 2; }
    done
    while IFS= read -r idx; do
        existing+=("$idx")
        if (( idx > maxidx )); then maxidx="$idx"; fi
    done < <(dex_indices "$apk" | sort -n)
    if (( ${#existing[@]} == 0 )); then
        echo "[FATAL] no classes*.dex found in $apk" >&2
        exit 2
    fi
    distinct="$(printf '%s\n' "${existing[@]}" | sort -un | wc -l)"
    if (( maxidx < 1 || distinct != maxidx )); then
        echo "[FATAL] existing dex numbering gap/dup in $apk: distinct=$distinct max=$maxidx [${existing[*]}]" >&2
        exit 2
    fi
    n1=$((maxidx + 1)); n2=$((maxidx + 2)); n3=$((maxidx + 3))
    echo "[inject] $(basename "$apk") existing dex max=$maxidx -> shim at classes${n1}.dex classes${n2}.dex classes${n3}.dex"
    w="$(mktemp -d "${TMPDIR:-/tmp}/shim.XXXXXX")"
    cp -f "$apk" "$w/work.apk"
    # drop the old v1 signature files so re-signing is clean
    ( cd "$w" && zip -q -d work.apk 'META-INF/*.SF' 'META-INF/*.RSA' 'META-INF/*.DSA' 'META-INF/*.EC' 'META-INF/MANIFEST.MF' 2>/dev/null || true )
    cp -f "$SHIM_DIR/classes2_kotlin.dex"  "$w/classes${n1}.dex"
    cp -f "$SHIM_DIR/classes3_uosplit.dex" "$w/classes${n2}.dex"
    cp -f "$SHIM_DIR/classes4_awindow.dex" "$w/classes${n3}.dex"
    ( cd "$w" && zip -q -X work.apk "classes${n1}.dex" "classes${n2}.dex" "classes${n3}.dex" )
    bt="$(ls -d "$ANDROID_HOME"/build-tools/* 2>/dev/null | sort -V | tail -n1)"
    [[ -x "$bt/zipalign" && -x "$bt/apksigner" ]] || { echo "[FATAL] zipalign/apksigner not found under $ANDROID_HOME/build-tools" >&2; exit 3; }
    : "${RELEASE_STORE_FILE:?SHIM_DIR injection needs signing.properties (RELEASE_STORE_FILE)}"
    "$bt/zipalign" -f -p 4 "$w/work.apk" "$w/aligned.apk"
    "$bt/apksigner" sign --ks "$RELEASE_STORE_FILE" --ks-pass "pass:$RELEASE_STORE_PASSWORD" \
        --ks-key-alias "$RELEASE_KEY_ALIAS" --key-pass "pass:$RELEASE_KEY_PASSWORD" \
        --out "$w/signed.apk" "$w/aligned.apk"
    "$bt/apksigner" verify "$w/signed.apk" >/dev/null 2>&1 || { echo "[FATAL] apksigner verify failed for $apk" >&2; exit 3; }
    mv -f "$w/signed.apk" "$apk"
    # post-injection assertion: produced dex numbering must stay contiguous
    while IFS= read -r idx; do
        oidx+=("$idx")
        if (( idx > omax )); then omax="$idx"; fi
    done < <(dex_indices "$apk" | sort -n)
    odist="$(printf '%s\n' "${oidx[@]}" | sort -un | wc -l)"
    echo "[dex] $(basename "$apk") -> $(printf '%s\n' "${oidx[@]}" | sort -n | tr '\n' ',') (count=$odist max=$omax)"
    if (( odist != omax || omax < 4 )); then
        echo "[FATAL] dex numbering NOT contiguous after shim injection in $apk: distinct=$odist max=$omax" >&2
        exit 4
    fi
    rm -rf "$w"
}

BUILD_STAMP="$(mktemp "${TMPDIR:-/tmp}/apkstamp.XXXXXX")"
trap 'rm -f "$BUILD_STAMP"' EXIT

./gradlew --no-daemon --console=plain \
    ${RELEASE_STORE_FILE:+-PRELEASE_STORE_FILE="$RELEASE_STORE_FILE"} \
    ${RELEASE_STORE_PASSWORD:+-PRELEASE_STORE_PASSWORD="$RELEASE_STORE_PASSWORD"} \
    ${RELEASE_KEY_ALIAS:+-PRELEASE_KEY_ALIAS="$RELEASE_KEY_ALIAS"} \
    ${RELEASE_KEY_PASSWORD:+-PRELEASE_KEY_PASSWORD="$RELEASE_KEY_PASSWORD"} \
    ${NETLAYER_KEY5:+-PNETLAYER_KEY5="$NETLAYER_KEY5"} \
    "$@"

# Only touch APKs produced by THIS run (older outputs in the same tree must not
# be injected a second time).
if [[ -n "${SHIM_DIR:-}" ]]; then
    for apk in app/build/outputs/apk/*/*.apk; do
        [[ -f "$apk" && "$apk" -nt "$BUILD_STAMP" ]] || continue
        inject_shim "$apk"
    done
fi

# Post-build assertion: when NETLAYER_KEY5 was injected, it must be readable
# inside some classes*.dex of the APK(s) produced by THIS run (it is a
# BuildConfig constant). Otherwise the property never reached the compiler and
# the build is unusable. Only APKs newer than BUILD_STAMP are considered --
# checking stale outputs from a previous variant would give a false pass.
if [[ -n "${NETLAYER_KEY5:-}" ]]; then
    salt_found=0
    for apk in app/build/outputs/apk/*/*.apk; do
        [[ -f "$apk" && "$apk" -nt "$BUILD_STAMP" ]] || continue
        while IFS= read -r entry; do
            case "$entry" in classes*.dex) ;; *) continue ;; esac
            # No grep -q (SIGPIPE under pipefail gives a false negative) and no
            # grep -x (the dex constant can run into adjacent printable text).
            if unzip -p "$apk" "$entry" 2>/dev/null | strings -a | grep -F "$NETLAYER_KEY5" >/dev/null; then
                echo "[salt] OK: NETLAYER_KEY5 baked into $apk"
                salt_found=1
                break
            fi
        done < <(unzip -Z1 "$apk" 2>/dev/null)
        [[ "$salt_found" -eq 1 ]] && break
    done
    if [[ "$salt_found" -ne 1 ]]; then
        echo "[FATAL] NETLAYER_KEY5 not baked into any APK produced by this run" >&2
        exit 5
    fi
fi
