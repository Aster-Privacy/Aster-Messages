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

ref="${1:-}"
out="${2:-}"
if [ -z "$ref" ] || [ -z "$out" ]; then
  echo "usage: bash scripts/build_fdroid_in_container.sh <git ref> <output dir>" >&2
  exit 2
fi

image="${ASTER_FDROID_IMAGE:-registry.gitlab.com/fdroid/fdroidserver:buildserver-trixie}"
repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
mkdir -p "$out"
out="$(cd "$out" && pwd)"

to_docker_path() {
  case "$(uname -s)" in
    MINGW*|MSYS*|CYGWIN*) cygpath -m "$1" ;;
    *) printf '%s' "$1" ;;
  esac
}

command -v docker >/dev/null || { echo "docker not found" >&2; exit 1; }
docker image inspect "$image" >/dev/null 2>&1 || docker pull "$image"

MSYS_NO_PATHCONV=1 MSYS2_ARG_CONV_EXCL='*' docker run --rm -i \
  -v "$(to_docker_path "$repo_root"):/src:ro" \
  -v "$(to_docker_path "$out"):/out" \
  -v aster_messages_fdroid_gradle:/home/vagrant/.gradle \
  -v aster_messages_fdroid_cache:/home/vagrant/.cache \
  -e "ref=$ref" \
  "$image" bash -s <<'IN_CONTAINER'
set -euo pipefail
source /etc/profile.d/bsenv.sh
export ANDROID_HOME="${ANDROID_HOME:-/opt/android-sdk}"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
export HOME=/home/vagrant
export GRADLE_USER_HOME=/home/vagrant/.gradle
export CACHEDIR=/home/vagrant/.cache/gradlew-fdroid
mkdir -p "$GRADLE_USER_HOME" "$CACHEDIR" /home/vagrant/build
git config --global --add safe.directory '*'
src=/home/vagrant/build/org.astermail.messages
git clone -q /src "$src"
cd "$src"
git checkout -q "$ref"
echo "building $(git rev-parse HEAD) inside $(. /etc/os-release && echo "$PRETTY_NAME")"
rm -f gradle/wrapper/gradle-wrapper.jar
ndk_dir="$ANDROID_HOME/ndk/27.2.12479018"
if [ ! -d "$ndk_dir" ]; then
  curl -fsSL -o /tmp/ndk.zip https://dl.google.com/android/repository/android-ndk-r27c-linux.zip
  mkdir -p "$ANDROID_HOME/ndk"
  unzip -q /tmp/ndk.zip -d /tmp/ndk
  mv /tmp/ndk/android-ndk-r27c "$ndk_dir"
fi
export ANDROID_NDK_HOME="$ndk_dir"
cd app
if ! command -v cc >/dev/null; then
  apt-get update -qq
  apt-get install -y -qq --no-install-recommends gcc libc6-dev >/dev/null
fi
curl -fsSL -o /tmp/rustup-init.sh https://sh.rustup.rs
sh /tmp/rustup-init.sh -y --default-toolchain 1.92.0 --profile minimal
source "$HOME/.cargo/env"
(cd ../rust/aster-crypto-ffi && rustup toolchain install && cargo install cargo-ndk --version 4.1.2 --locked)
bash ../rust/aster-crypto-ffi/scripts/build_android.sh
gradlew-fdroid assembleRelease bundleRelease
cp build/outputs/apk/release/app-release-unsigned.apk /out/app-release-unsigned.apk
cp build/outputs/bundle/release/app-release.aab /out/app-release.aab
IN_CONTAINER

[ -f "$out/app-release-unsigned.apk" ] || { echo "container build produced no APK" >&2; exit 1; }
echo "built in $image: $out/app-release-unsigned.apk"
