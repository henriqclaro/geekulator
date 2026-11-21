#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
CORE_DIR="$REPO_ROOT/calc-core"
JNI_LIBS_DIR="$REPO_ROOT/android/app/src/main/jniLibs"
KT_OUT_DIR="$REPO_ROOT/android/app/src/main/java"
EXPECTED_KT="$KT_OUT_DIR/com/geekulator/app/ffi/calc_ffi.kt"

if ! command -v cargo-ndk >/dev/null 2>&1; then
  echo "Error: cargo-ndk not found in PATH" >&2
  exit 1
fi

if [ -z "${ANDROID_NDK_HOME:-}" ]; then
  if [ -n "${ANDROID_HOME:-}" ] && [ -d "$ANDROID_HOME/ndk" ]; then
    ANDROID_NDK_HOME="$(ls -1d "$ANDROID_HOME"/ndk/* 2>/dev/null | sort -V | tail -n 1 || true)"
    export ANDROID_NDK_HOME
  fi
fi

if [ -z "${ANDROID_NDK_HOME:-}" ] || [ ! -d "$ANDROID_NDK_HOME" ]; then
  echo "Error: ANDROID_NDK_HOME is not set or does not exist" >&2
  exit 1
fi

cd "$CORE_DIR"

cargo ndk \
  -t arm64-v8a \
  -t x86_64 \
  -P 26 \
  -o "$JNI_LIBS_DIR" \
  build -p calc-ffi --release

cargo run \
  -p calc-ffi \
  --features bindgen-cli \
  --bin uniffi-bindgen \
  -- generate \
  --language kotlin \
  --no-format \
  --metadata-no-deps \
  --out-dir "$KT_OUT_DIR" \
  "$JNI_LIBS_DIR/arm64-v8a/libcalc_ffi.so"

if [ ! -f "$EXPECTED_KT" ] || ! grep -q '^package com\.geekulator\.app\.ffi$' "$EXPECTED_KT"; then
  echo "Error: expected Kotlin bindings missing or wrong package at $EXPECTED_KT" >&2
  exit 1
fi
