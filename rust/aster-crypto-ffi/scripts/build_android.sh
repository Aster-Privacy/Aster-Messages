#!/usr/bin/env bash
#
# Aster Communications Inc.
#
# Copyright (c) 2026 Aster Communications Inc.
#
# This file is part of this project.
#
# This program is free software: you can redistribute it and/or modify
# it under the terms of the GNU Affero General Public License as published by
# the Free Software Foundation, either version 3 of the License, or
# (at your option) any later version.
#
# This program is distributed in the hope that it will be useful,
# but WITHOUT ANY WARRANTY; without even the implied warranty of
# MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
# GNU Affero General Public License for more details.
#
# You should have received a copy of the GNU Affero General Public License
# along with this program. If not, see <https://www.gnu.org/licenses/>.
#

set -euo pipefail

script_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
crate_dir="$(dirname "$script_dir")"
repo_root="$(cd "$crate_dir/../.." && pwd)"
android_jni_dir="${ANDROID_JNI_DIR:-$repo_root/core-crypto/src/main/jniLibs}"

cd "$crate_dir"

required_cargo_ndk="4.1.2"

if ! command -v cargo-ndk >/dev/null 2>&1; then
    echo "cargo-ndk $required_cargo_ndk is required. Install with: cargo install cargo-ndk --version $required_cargo_ndk --locked" >&2
    exit 1
fi

installed_cargo_ndk="$(cargo ndk --version 2>/dev/null | awk '{print $NF}')"
if [ "$installed_cargo_ndk" != "$required_cargo_ndk" ]; then
    echo "cargo-ndk $required_cargo_ndk is required, found ${installed_cargo_ndk:-unknown}. Install with: cargo install cargo-ndk --version $required_cargo_ndk --locked --force" >&2
    exit 1
fi

mkdir -p "$android_jni_dir"

cargo_home="${CARGO_HOME:-$HOME/.cargo}"
rust_sysroot="$(rustc --print sysroot)"
sep=$(printf '')
export CARGO_ENCODED_RUSTFLAGS="--remap-path-prefix=${cargo_home}=/cargo${sep}--remap-path-prefix=${repo_root}=/build${sep}--remap-path-prefix=${rust_sysroot}=/rust"
unset RUSTFLAGS

cargo ndk \
    -t arm64-v8a \
    -t armeabi-v7a \
    -t x86_64 \
    -o "$android_jni_dir" \
    build --release --locked

echo "built libaster_crypto_ffi.so into $android_jni_dir"
