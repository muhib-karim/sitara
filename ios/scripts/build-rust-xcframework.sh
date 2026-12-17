#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/../.." && pwd)"
cd "${REPO_ROOT}"

# Cargo.toml sets `strip = "symbols"` for release cdylib/WASM size; disable stripping
# so Apple static archives retain exported C-ABI symbols for ld and `nm -gU`.
export CARGO_PROFILE_RELEASE_STRIP=none

MANIFEST_PATH="rust/sitara-core/Cargo.toml"
HEADERS_DIR="rust/sitara-core/include"
IOS_DEVICE_TARGET="aarch64-apple-ios"
IOS_SIM_TARGET="aarch64-apple-ios-sim"
IOS_DEVICE_LIB="rust/sitara-core/target/${IOS_DEVICE_TARGET}/release/libsitara_core.a"
IOS_SIM_LIB="rust/sitara-core/target/${IOS_SIM_TARGET}/release/libsitara_core.a"
OUT_XCFRAMEWORK="ios/Frameworks/SitaraCore.xcframework"

if [[ ! -f "${HEADERS_DIR}/sitara_core.h" || ! -f "${HEADERS_DIR}/module.modulemap" ]]; then
    echo "ERROR: Missing C header or module.modulemap in ${HEADERS_DIR}" >&2
    exit 1
fi

echo "==> Building sitara-core for ${IOS_DEVICE_TARGET}..."
cargo build --manifest-path "${MANIFEST_PATH}" --release --target "${IOS_DEVICE_TARGET}"

echo "==> Building sitara-core for ${IOS_SIM_TARGET}..."
cargo build --manifest-path "${MANIFEST_PATH}" --release --target "${IOS_SIM_TARGET}"

verify_exports() {
    local archive="$1"
    if [[ ! -f "${archive}" ]]; then
        echo "ERROR: Expected static archive not found: ${archive}" >&2
        exit 1
    fi
    local syms
    syms="$(nm -gU "${archive}")"
    for sym in _sitara_studio_dsp_new _sitara_library_index_new_packed _sitara_parse_lyrics_json; do
        if ! grep -Eq "(^|[[:space:]])${sym}([[:space:]]|\$)" <<< "${syms}"; then
            echo "ERROR: Missing exported symbol ${sym} in ${archive}" >&2
            exit 1
        fi
    done
    echo "==> Verified C-ABI exports in ${archive}"
}

verify_exports "${IOS_DEVICE_LIB}"
verify_exports "${IOS_SIM_LIB}"

mkdir -p ios/Frameworks
rm -rf "${OUT_XCFRAMEWORK}"

echo "==> Creating ${OUT_XCFRAMEWORK}..."
xcodebuild -create-xcframework \
    -library "${IOS_DEVICE_LIB}" -headers "${HEADERS_DIR}" \
    -library "${IOS_SIM_LIB}" -headers "${HEADERS_DIR}" \
    -output "${OUT_XCFRAMEWORK}"

echo "==> Built ${OUT_XCFRAMEWORK} successfully."
