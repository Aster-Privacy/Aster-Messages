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

ver="${1:-}"
if [ -z "$ver" ]; then
  echo "usage: bash scripts/release.sh <version> [--dry-run]" >&2
  exit 2
fi
shift
dry_run=0
for a in "$@"; do
  if [ "$a" = "--dry-run" ]; then dry_run=1; fi
done

repo="Aster-Privacy/Aster-Messages"
repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
work="${ASTER_RELEASE_WORKDIR:-$repo_root/../.release_work}"
clone="$work/Aster-Messages-$ver"
out_dir="$work/out-$ver"
notes="$work/messages-notes-$ver.md"
cert_sha="02d7cec31d176053c4daee7fb30e839f18281bc72438c5000f1167e8b601eb1c"
store_file="${ASTER_MESSAGES_STORE_FILE:-}"
key_alias="${ASTER_MESSAGES_KEY_ALIAS:-aster-messages}"

say() { echo; echo "== $* =="; }
die() { echo "FAIL: $*" >&2; exit 1; }

say "preflight"
sdk="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-${LOCALAPPDATA:-}/Android/Sdk}}"
apksigner=""
for bt in 36.0.0 35.0.0; do
  for cand in "$sdk/build-tools/$bt/apksigner.bat" "$sdk/build-tools/$bt/apksigner"; do
    if [ -f "$cand" ] && [ -z "$apksigner" ]; then apksigner="$cand"; fi
  done
done
[ -n "$apksigner" ] || die "apksigner 35 or newer not found under $sdk/build-tools"
command -v jarsigner >/dev/null || die "jarsigner not found, install a JDK"
command -v gh >/dev/null || die "gh CLI not found"
command -v docker >/dev/null || die "docker not found, the release builds inside the F-Droid buildserver image"
docker info >/dev/null 2>&1 || die "docker is not running"
gh auth status >/dev/null 2>&1 || die "gh is not authenticated"
[ -n "$store_file" ] && [ -f "$store_file" ] || die "set ASTER_MESSAGES_STORE_FILE to the upload keystore"
[ -n "${ASTER_MESSAGES_STORE_PASSWORD:-}" ] || die "set ASTER_MESSAGES_STORE_PASSWORD"
export ASTER_MESSAGES_KEY_PASSWORD="${ASTER_MESSAGES_KEY_PASSWORD:-$ASTER_MESSAGES_STORE_PASSWORD}"
[ -s "$notes" ] || die "no release notes at $notes"
grep -qiE '([0-9a-f]{2}:){31}[0-9a-f]{2}' "$notes" && die "notes carry a fingerprint, release.sh appends scripts/apk_verification.md"
echo "apksigner: $apksigner"
echo "notes:     $notes"

if git ls-remote --tags "https://github.com/$repo.git" "refs/tags/v$ver" | grep -q .; then
  die "tag v$ver already exists on the remote"
fi

say "clean clone"
rm -rf "$clone"
mkdir -p "$work"
branch="${ASTER_RELEASE_BRANCH:-main}"
[ "$branch" = "main" ] || [ "$dry_run" = 1 ] || die "only main can be released, use --dry-run to test $branch"
gh repo clone "$repo" "$clone" -- -q --branch "$branch"
cd "$clone"
head_sha="$(git rev-parse HEAD)"
echo "HEAD $head_sha"

vc=$(grep -oE 'versionCode = [0-9]+' app/build.gradle.kts | grep -oE '[0-9]+' | head -1)
vn=$(grep -oE 'versionName = "[^"]+"' app/build.gradle.kts | cut -d'"' -f2 | head -1)
[ "$vn" = "$ver" ] || die "main has versionName $vn, bump it to $ver through a pull request first"
for tag in $(git tag -l 'v*'); do
  tag_vc=$(git show "$tag:app/build.gradle.kts" 2>/dev/null | grep -oE 'versionCode = [0-9]+' | grep -oE '[0-9]+' | head -1)
  if [ -n "$tag_vc" ] && [ "$tag_vc" -ge "$vc" ]; then die "versionCode $vc is not higher than $tag ($tag_vc)"; fi
done
echo "version:   $ver (versionCode $vc)"

changelog="fastlane/metadata/android/en-US/changelogs/$vc.txt"
[ -f "$changelog" ] || die "missing Play changelog $changelog, merge it to main first"
size=$(wc -c < "$changelog")
[ "$size" -le 500 ] || die "Play changelog is ${size}B, cap is 500B"
echo "Play changelog $changelog is ${size}B"

if [ "${ASTER_SKIP_CI_CHECK:-0}" != "1" ]; then
  ci=$(gh api "repos/$repo/commits/$head_sha/check-runs" \
    -q '[.check_runs[] | "\(.conclusion // "pending") \(.name)"] | .[]' 2>/dev/null || true)
  if echo "$ci" | grep -qE '^(failure|timed_out|cancelled|pending) '; then
    echo "$ci" >&2
    die "CI is not green on $head_sha, fix main first or set ASTER_SKIP_CI_CHECK=1"
  fi
  echo "CI on $head_sha: ${ci:-no checks reported}"
fi

git tag -a "v$ver" -m "v$ver"
echo "tagged v$ver at $head_sha"

say "build (unsigned, F-Droid buildserver container)"
bash scripts/build_fdroid_in_container.sh "v$ver" "$work/build-$ver"
unsigned="$work/build-$ver/app-release-unsigned.apk"
unsigned_aab="$work/build-$ver/app-release.aab"
[ -f "$unsigned" ] || die "APK not produced at $unsigned"
[ -f "$unsigned_aab" ] || die "AAB not produced at $unsigned_aab"

say "sign"
rm -rf "$out_dir"
mkdir -p "$out_dir"
"$apksigner" sign --ks "$store_file" --ks-key-alias "$key_alias" \
  --ks-pass env:ASTER_MESSAGES_STORE_PASSWORD --key-pass env:ASTER_MESSAGES_KEY_PASSWORD \
  --alignment-preserved --out "$out_dir/Aster-Messages-$ver.apk" "$unsigned"
cp "$out_dir/Aster-Messages-$ver.apk" "$out_dir/Aster-Messages.apk"
cp "$unsigned_aab" "$out_dir/Aster-Messages-$ver.aab"
jarsigner -keystore "$store_file" -storepass:env ASTER_MESSAGES_STORE_PASSWORD \
  -keypass:env ASTER_MESSAGES_KEY_PASSWORD -sigalg SHA256withRSA -digestalg SHA-256 \
  "$out_dir/Aster-Messages-$ver.aab" "$key_alias" >/dev/null

say "verify"
got=$("$apksigner" verify --print-certs "$out_dir/Aster-Messages.apk" | grep -i "SHA-256 digest" | head -1 | grep -oE '[0-9a-f]{64}')
[ "$got" = "$cert_sha" ] || die "APK signer is $got, expected $cert_sha"
echo "  OK APK signed by $cert_sha"
jarsigner -verify "$out_dir/Aster-Messages-$ver.aab" >/dev/null || die "AAB signature does not verify"
echo "  OK AAB signature verifies"

bad=$(python - "$out_dir/Aster-Messages.apk" <<'PY'
import struct, sys, zipfile
data = open(sys.argv[1], "rb").read()
n = 0
for zi in zipfile.ZipFile(sys.argv[1]).infolist():
    if zi.filename.startswith("META-INF/"):
        continue
    off = zi.header_offset
    nm_len, ex_len = struct.unpack_from("<HH", data, off + 26)
    ex = data[off + 30 + nm_len: off + 30 + nm_len + ex_len]
    i = 0
    while i + 4 <= len(ex):
        hid, sz = struct.unpack_from("<HH", ex, i)
        if hid == 0xd935:
            n += 1
            break
        i += 4 + sz
print(n)
PY
)
[ "$bad" = "0" ] || die "$bad entries carry 0xd935 padding, --alignment-preserved was missed"
echo "  OK alignment preserved"

check=$(python - "$out_dir/Aster-Messages.apk" <<'PY'
import re, sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
names = z.namelist()
problems = []
for abi in ("arm64-v8a", "armeabi-v7a", "x86_64"):
    if "lib/%s/libaster_crypto_ffi.so" % abi not in names:
        problems.append("missing lib/%s/libaster_crypto_ffi.so" % abi)
for n in names:
    if (re.search(r"\.(html|js|css|json|txt)$", n) or n.startswith("META-INF/services/")) and b"\r" in z.read(n):
        problems.append("CRLF in " + n)
dex = b"".join(z.read(n) for n in names if re.match(r"classes\d*\.dex$", n))
for marker in (b"com/google/android/gms", b"com/google/firebase", b"com/google/android/play"):
    if marker in dex:
        problems.append("proprietary class " + marker.decode())
print("\n".join(problems))
PY
)
[ -z "$check" ] || die "$check"
echo "  OK native libraries present, LF text assets, no proprietary Google classes"

cat "$notes" "$clone/scripts/apk_verification.md" > "$out_dir/notes.md"

if [ "$dry_run" = 1 ]; then
  say "dry run complete"
  echo "artifacts in $out_dir"
  echo "nothing pushed, nothing published"
  exit 0
fi

say "push tag"
git push origin "v$ver"

say "GitHub release"
gh release create "v$ver" --repo "$repo" --title "v$ver" --notes-file "$out_dir/notes.md" \
  "$out_dir/Aster-Messages.apk" "$out_dir/Aster-Messages-$ver.apk"

say "Google Play"
play_key="${ASTER_PLAY_SERVICE_ACCOUNT_JSON:-}"
if [ -n "$play_key" ] && [ -f "$play_key" ] && command -v fastlane >/dev/null; then
  fastlane supply --aab "$out_dir/Aster-Messages-$ver.aab" --json_key "$play_key" \
    --package_name org.astermail.messages --track production --release_status completed \
    --skip_upload_metadata --skip_upload_images --skip_upload_screenshots
  echo "uploaded to Play production"
else
  mkdir -p "$HOME/Downloads"
  cp "$out_dir/Aster-Messages-$ver.aab" "$HOME/Downloads/"
  echo "NOT automated: set ASTER_PLAY_SERVICE_ACCOUNT_JSON and install fastlane to upload."
  echo "AAB copied to ~/Downloads for manual upload."
fi

echo
echo "Release $ver published."
echo "F-Droid picks the tag up on its own build cycle and verifies Aster-Messages-$ver.apk against its rebuild."
