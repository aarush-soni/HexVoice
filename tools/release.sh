#!/usr/bin/env bash
# Usage: bash tools/release.sh 0.1.1 "What changed"
set -u
cd "$(dirname "$0")/.." || exit 1
[ $# -ge 1 ] || { echo 'Usage: bash tools/release.sh 0.1.1 "What changed"'; exit 1; }
echo "$1" > VERSION
printf '## HexVoice %s\n\n- %s\n' "$1" "${2:-Bug fixes and improvements.}" > RELEASE_NOTES.md
git add -A && git commit -m "HexVoice $1" && git push
