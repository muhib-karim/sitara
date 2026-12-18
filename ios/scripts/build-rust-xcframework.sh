#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/../.." && pwd)"
cd "${REPO_ROOT}"

# Cargo.toml sets `strip = "symbols"` and `lto = "fat"` for release cdylib/WASM size.
# On iOS staticlib archives, disable LTO, bitcode embedding, and symbol stripping so
# Rust 1.100 (LLVM 23) emits pure arm64 Mach-O object files without LLVM bitcode segments
# that conflict with Xcode 16.x's older LLVM reader during `nm` / linking.
export CARGO_PROFILE_RELEASE_STRIP=none
export CARGO_PROFILE_RELEASE_LTO=false
export RUSTFLAGS="-C embed-bitcode=no ${RUSTFLAGS:-}"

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
    local syms nm_status=0
    syms="$(nm -gU "${archive}" 2>&1)" || nm_status=$?
    if [[ "${nm_status}" -ne 0 ]]; then
        echo "==> Full-archive nm exited ${nm_status}; inspecting sitara_core Mach-O objects directly..." >&2
        local tmpdir abs_archive
        tmpdir="$(mktemp -d)"
        abs_archive="$(cd "$(dirname "${archive}")" && pwd)/$(basename "${archive}")"
        (
            cd "${tmpdir}"
            ar x "${abs_archive}"
            file sitara_core*.o
            nm -gU sitara_core*.o
        ) > "${tmpdir}/syms.txt"
        syms="$(cat "${tmpdir}/syms.txt")"
        rm -rf "${tmpdir}"
    fi
    for sym in _sitara_studio_dsp_new _sitara_library_index_new_packed _sitara_parse_lyrics_json; do
        if ! grep -Eq "(^|[[:space:]])${sym}([[:space:]]|\$)" <<< "${syms}"; then
            echo "ERROR: Missing exported symbol ${sym} in ${archive}" >&2
            echo "${syms}" | head -n 40 >&2
            exit 1
        fi
    done
    echo "==> Verified C-ABI exports in ${archive} (nm_status=${nm_status})"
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
