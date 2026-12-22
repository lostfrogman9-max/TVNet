#!/usr/bin/env bash
# Kompilasi inti Rust ke app/src/main/jniLibs. Butuh Android NDK r23+ di ANDROID_NDK_HOME.
set -euo pipefail
cd "$(dirname "$0")"
case "$(uname -s)" in Darwin) host=darwin-x86_64 ;; *) host=linux-x86_64 ;; esac
bin="${ANDROID_NDK_HOME:?ANDROID_NDK_HOME belum diatur}/toolchains/llvm/prebuilt/$host/bin"
export CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER="$bin/aarch64-linux-android21-clang"
export CARGO_TARGET_ARMV7_LINUX_ANDROIDEABI_LINKER="$bin/armv7a-linux-androideabi21-clang"
# Android 15+ bisa memakai halaman memori 16 KB.
export RUSTFLAGS="-C link-arg=-Wl,-z,max-page-size=16384"

build() {
    rustup target add "$1"
    cargo build --release --locked --lib --manifest-path core/Cargo.toml --target "$1"
    mkdir -p "app/src/main/jniLibs/$2"
    cp "core/target/$1/release/libringantv.so" "app/src/main/jniLibs/$2/"
}
build aarch64-linux-android arm64-v8a
build armv7-linux-androideabi armeabi-v7a
