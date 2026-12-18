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

repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
mail_root="${1:-$repo_root/../Aster-Android}"
list="$repo_root/core-design/SHARED_FILES"

if [ ! -d "$mail_root/core-design" ]; then
  echo "usage: bash scripts/sync_core_design.sh <path to Aster-Android checkout>" >&2
  echo "no core-design directory under: $mail_root" >&2
  exit 2
fi
mail_root="$(cd "$mail_root" && pwd)"

missing=0
while IFS= read -r rel || [ -n "$rel" ]; do
  rel="${rel%$'\r'}"
  [ -z "$rel" ] && continue
  if [ ! -f "$mail_root/core-design/$rel" ]; then
    echo "missing upstream: core-design/$rel" >&2
    missing=1
  fi
done < "$list"
if [ "$missing" -ne 0 ]; then
  echo "nothing copied: update core-design/SHARED_FILES first" >&2
  exit 1
fi

copied=0
while IFS= read -r rel || [ -n "$rel" ]; do
  rel="${rel%$'\r'}"
  [ -z "$rel" ] && continue
  src="$mail_root/core-design/$rel"
  dst="$repo_root/core-design/$rel"
  if [ -f "$dst" ] && cmp -s "$src" "$dst"; then
    continue
  fi
  mkdir -p "$(dirname "$dst")"
  cp "$src" "$dst"
  echo "synced core-design/$rel"
  copied=$((copied + 1))
done < "$list"

untracked=""
if git -C "$mail_root" rev-parse --is-inside-work-tree >/dev/null 2>&1; then
  while IFS= read -r rel; do
    [ "$rel" = "build.gradle.kts" ] && continue
    [ "${rel#.}" != "$rel" ] && continue
    if ! grep -qxF "$rel" <(tr -d '\r' < "$list"); then
      untracked="$untracked core-design/$rel"
    fi
  done < <(git -C "$mail_root/core-design" ls-files)
fi

echo "$copied file(s) updated from $mail_root"
if [ -n "$untracked" ]; then
  echo "upstream files not listed in core-design/SHARED_FILES:" >&2
  for f in $untracked; do echo "  $f" >&2; done
fi
