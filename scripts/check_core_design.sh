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
  echo "usage: bash scripts/check_core_design.sh <path to Aster-Android checkout>" >&2
  echo "no core-design directory under: $mail_root" >&2
  exit 2
fi

normalized() {
  case "$1" in
    *.ttf|*.otf|*.png|*.jpg|*.webp|*.wav|*.jar) cat "$1" ;;
    *) sed '1s/^\xEF\xBB\xBF//' "$1" | tr -d '\r' ;;
  esac
}

drift=0
while IFS= read -r rel || [ -n "$rel" ]; do
  rel="${rel%$'\r'}"
  [ -z "$rel" ] && continue
  src="$mail_root/core-design/$rel"
  dst="$repo_root/core-design/$rel"
  if [ ! -f "$src" ]; then
    echo "missing upstream: core-design/$rel"
    drift=1
  elif [ ! -f "$dst" ]; then
    echo "missing here: core-design/$rel"
    drift=1
  elif ! cmp -s <(normalized "$src") <(normalized "$dst"); then
    echo "drift: core-design/$rel"
    drift=1
  fi
done < "$list"

if [ "$drift" -ne 0 ]; then
  echo "core-design differs from $mail_root; run: bash scripts/sync_core_design.sh <path>" >&2
  exit 1
fi
echo "core-design matches $mail_root"
